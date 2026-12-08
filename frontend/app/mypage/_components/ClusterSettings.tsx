"use client";

import { useEffect, useRef, useState, type DragEvent, type FormEvent } from "react";
import type { Cluster, UserCluster } from "@/app/feed/_lib/types";
import styles from "@/app/mypage/clusters/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";

// 알고리즘 클러스터 검색과 설정(/mypage/clusters).
// - 검색: 공개 클러스터를 이름 일부로 찾는다(GET /api/feeds/clusters?q=&page=, 50개씩).
// - 설정: 내 클러스터(GET /api/feeds/clusters/me)를 고친 뒤 '적용'을 누르면 목록을 통째로 보낸다(PUT, 최대 200개).
//   적용하기 전까지는 화면에서만 바뀐다.
// - 추가: 검색 결과를 설정 상자로 끌어 놓거나, 눌러서 고른 뒤 '추가'. 입력칸에 이름을 정확히 적고 '추가'해도 된다.
// - 삭제: 설정의 클러스터를 상자 밖으로 끌어 놓거나, 눌러서 고른 뒤 '삭제'.

/** 설정할 수 있는 최대 수. 백엔드 UserCluster.MAX_PER_USER와 같다 */
const MAX_CLUSTERS = 200;
/** 검색어 최대 길이. 백엔드 검색(q)과 같다 */
const QUERY_MAX_LENGTH = 50;
/** 이름으로 추가할 때 같은 이름을 찾아볼 검색 페이지 수(한 페이지 50개). 요청이 끝없이 이어지지 않게 막는다 */
const NAME_LOOKUP_MAX_PAGES = 10;
/** 끌어 옮기는 데이터 종류. 글자(text/plain)로 두면 입력칸에 놓을 때 이름이 들어가 버려서 따로 둔다 */
const DRAG_TYPE = "application/x-trendizm-cluster";

type Item = { id: number; name: string };

type Search = {
  query: string;
  results: Item[];
  total: number;
  /** 마지막으로 받은 페이지(0부터) */
  page: number;
  hasNext: boolean;
};

type Message = { tone: "info" | "error"; text: string };

/** 끌고 있는 알약. result: 검색 결과(설정 상자에 놓으면 추가), setting: 설정(상자 밖에 놓으면 삭제) */
type Drag = { from: "result" | "setting"; item: Item };

const toItem = ({ id, name }: Item): Item => ({ id, name });

function sameIds(a: Item[], b: Item[]) {
  const ids = new Set(a.map((item) => item.id));
  return a.length === b.length && b.every((item) => ids.has(item.id));
}

function errorText(error: unknown, fallback: string) {
  // 400은 백엔드가 이유를 알려 준다(없는 클러스터, 검색어 길이 등)
  return error instanceof ApiError && error.status === 400 ? error.message : fallback;
}

/** 이름으로 찾은 결과. missing: 그 이름의 클러스터가 없다. tooMany: 찾아본 페이지에는 없었는데 결과가 더 남았다 */
type NameLookup = { status: "found"; item: Item } | { status: "missing" | "tooMany" };

/**
 * 이름이 똑같은(대소문자 무시) 공개 클러스터를 찾는다.
 * 검색은 이름 일부로 찾아 최근에 만든 것부터 50개씩 주므로, 그 글자가 들어간 클러스터가 많으면 같은 이름이 뒤 페이지에 있다.
 * 찾을 때까지 다음 페이지를 이어서 본다(NAME_LOOKUP_MAX_PAGES까지)
 */
async function findByName(name: string): Promise<NameLookup> {
  const target = name.toLowerCase();
  for (let page = 0; page < NAME_LOOKUP_MAX_PAGES; page++) {
    const result = await apiFetch<PageResponse<Cluster>>(
      `/api/feeds/clusters?${new URLSearchParams({ q: name, page: String(page) })}`,
    );
    const found = result.content.find((cluster) => cluster.name.toLowerCase() === target);
    if (found) {
      return { status: "found", item: toItem(found) };
    }
    if (!result.hasNext) {
      return { status: "missing" };
    }
  }
  return { status: "tooMany" };
}

export default function ClusterSettings() {
  /** 적용된(서버에 저장된) 목록. 불러오기 전이나 실패하면 null이고, 그동안은 추가·삭제·적용을 막는다 */
  const [saved, setSaved] = useState<Item[] | null>(null);
  const [loadFailed, setLoadFailed] = useState(false);
  /** 고치는 중인 목록 */
  const [draft, setDraft] = useState<Item[]>([]);
  const [selectedSettings, setSelectedSettings] = useState<Set<number>>(new Set());

  const [query, setQuery] = useState("");
  const [search, setSearch] = useState<Search | null>(null);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [selectedResults, setSelectedResults] = useState<Set<number>>(new Set());

  /** 이름으로 추가할 클러스터 */
  const [name, setName] = useState("");
  const [adding, setAdding] = useState(false);
  const [applying, setApplying] = useState(false);
  const [message, setMessage] = useState<Message | null>(null);
  /** 검색 결과를 설정 상자 위로 끌고 있는지 */
  const [dropActive, setDropActive] = useState(false);

  const dragRef = useRef<Drag | null>(null);
  const settingsRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let active = true;
    apiFetch<UserCluster[]>("/api/feeds/clusters/me").then(
      (loaded) => {
        if (active) {
          setSaved(loaded.map(toItem));
          setDraft(loaded.map(toItem));
        }
      },
      () => {
        if (active) setLoadFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, []);

  // 설정의 클러스터는 화면 어디에 놓아도 받는다. 설정 상자 밖이면 삭제한다(상자 안이면 그대로 둔다)
  useEffect(() => {
    function onDragOver(event: globalThis.DragEvent) {
      if (dragRef.current?.from === "setting") {
        event.preventDefault();
      }
    }
    function onDrop(event: globalThis.DragEvent) {
      const drag = dragRef.current;
      if (drag?.from !== "setting") {
        return;
      }
      event.preventDefault();
      if (!settingsRef.current?.contains(event.target as Node)) {
        setDraft((previous) => previous.filter((item) => item.id !== drag.item.id));
        setMessage(null);
      }
    }
    document.addEventListener("dragover", onDragOver);
    document.addEventListener("drop", onDrop);
    return () => {
      document.removeEventListener("dragover", onDragOver);
      document.removeEventListener("drop", onDrop);
    };
  }, []);

  const ready = saved !== null;
  const draftIds = new Set(draft.map((item) => item.id));
  const changed = ready && !sameIds(saved, draft);
  const pickedResults = search?.results.filter((item) => selectedResults.has(item.id) && !draftIds.has(item.id)) ?? [];
  const pickedSettingCount = draft.filter((item) => selectedSettings.has(item.id)).length;

  async function fetchResults(q: string, page: number) {
    setSearching(true);
    setSearchError(null);
    try {
      const result = await apiFetch<PageResponse<Cluster>>(
        `/api/feeds/clusters?${new URLSearchParams({ q, page: String(page) })}`,
      );
      const items = result.content.map(toItem);
      setSearch((previous) => {
        if (page === 0 || !previous) {
          return { query: q, results: items, total: result.totalElements, page, hasNext: result.hasNext };
        }
        const shown = new Set(previous.results.map((item) => item.id));
        return {
          ...previous,
          results: [...previous.results, ...items.filter((item) => !shown.has(item.id))],
          total: result.totalElements,
          page,
          hasNext: result.hasNext,
        };
      });
      if (page === 0) {
        setSelectedResults(new Set());
      }
    } catch (error) {
      setSearchError(errorText(error, "검색하지 못했어요. 잠시 후 다시 시도해 주세요."));
    } finally {
      setSearching(false);
    }
  }

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const q = query.trim();
    if (!q) {
      setSearchError("검색어를 입력해 주세요.");
      return;
    }
    fetchResults(q, 0);
  }

  /** 설정에 넣는다. 이미 있는 것은 건너뛰고, 최대 수를 넘으면 넣지 않는다. 넣었으면 true */
  function addItems(items: Item[]): boolean {
    const added = items.filter((item, index) => !draftIds.has(item.id) && items.findIndex((other) => other.id === item.id) === index);
    if (draft.length + added.length > MAX_CLUSTERS) {
      setMessage({ tone: "error", text: `클러스터는 ${MAX_CLUSTERS}개까지 설정할 수 있어요.` });
      return false;
    }
    setDraft([...draft, ...added]);
    setMessage(null);
    return true;
  }

  /** '추가': 고른 검색 결과와, 입력칸에 이름을 적었으면 그 이름의 클러스터를 넣는다 */
  async function submitAdd(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!ready || adding) {
      return;
    }
    const typed = name.trim();
    let byName: Item | null = null;
    if (typed) {
      setAdding(true);
      let lookup: NameLookup;
      try {
        lookup = await findByName(typed);
      } catch (error) {
        setMessage({ tone: "error", text: errorText(error, "클러스터를 찾지 못했어요. 잠시 후 다시 시도해 주세요.") });
        return;
      } finally {
        setAdding(false);
      }
      if (lookup.status !== "found") {
        setMessage({
          tone: "error",
          text:
            lookup.status === "missing"
              ? `'${typed}' 클러스터가 없어요. 위에서 검색해 골라 주세요.`
              : `'${typed}'이(가) 들어간 클러스터가 많아 찾지 못했어요. 위에서 검색해 골라 주세요.`,
        });
        return;
      }
      byName = lookup.item;
    }
    if (addItems(byName ? [...pickedResults, byName] : pickedResults)) {
      setSelectedResults(new Set());
      setName("");
    }
  }

  function removeSelected() {
    setDraft(draft.filter((item) => !selectedSettings.has(item.id)));
    setSelectedSettings(new Set());
    setMessage(null);
  }

  async function apply() {
    if (!changed || applying) {
      return;
    }
    setApplying(true);
    setMessage(null);
    try {
      const result = await apiFetch<UserCluster[]>("/api/feeds/clusters/me", {
        method: "PUT",
        body: { clusterIds: draft.map((item) => item.id) },
      });
      // 적용한 목록은 연관도 순으로 돌아온다
      setSaved(result.map(toItem));
      setDraft(result.map(toItem));
      setSelectedSettings(new Set());
      setMessage({ tone: "info", text: "적용했어요. 피드와 알고리즘 클러스터가 새 설정으로 바뀌어요." });
    } catch (error) {
      setMessage({ tone: "error", text: errorText(error, "적용하지 못했어요. 잠시 후 다시 시도해 주세요.") });
    } finally {
      setApplying(false);
    }
  }

  function toggle(set: Set<number>, id: number) {
    const next = new Set(set);
    if (!next.delete(id)) {
      next.add(id);
    }
    return next;
  }

  function startDrag(event: DragEvent<HTMLElement>, drag: Drag) {
    dragRef.current = drag;
    event.dataTransfer.setData(DRAG_TYPE, String(drag.item.id));
    event.dataTransfer.effectAllowed = drag.from === "result" ? "copy" : "move";
  }

  function endDrag() {
    dragRef.current = null;
    setDropActive(false);
  }

  // 설정 상자: 검색 결과를 놓으면 추가한다
  function dragOverSettings(event: DragEvent<HTMLDivElement>) {
    if (dragRef.current?.from === "result" && ready) {
      event.preventDefault();
      event.dataTransfer.dropEffect = "copy";
      setDropActive(true);
    }
  }

  function dragLeaveSettings(event: DragEvent<HTMLDivElement>) {
    if (!event.currentTarget.contains(event.relatedTarget as Node | null)) {
      setDropActive(false);
    }
  }

  function dropOnSettings(event: DragEvent<HTMLDivElement>) {
    const drag = dragRef.current;
    setDropActive(false);
    if (drag?.from === "result" && ready) {
      event.preventDefault();
      addItems([drag.item]);
    }
  }

  return (
    <>
      <section>
        <h1 className={styles.title}>클러스터 검색</h1>
        <form className={`search-field ${styles.search}`} onSubmit={submitSearch} role="search">
          <Icon name="search" size={18} />
          <input
            type="search"
            name="query"
            aria-label="클러스터 검색어"
            placeholder="검색어"
            maxLength={QUERY_MAX_LENGTH}
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <button type="submit" className="btn btn-primary btn-sm btn-pill" disabled={searching}>
            검색
          </button>
        </form>
        {searchError && (
          <p role="alert" className={`text-danger ${styles.message}`}>
            {searchError}
          </p>
        )}

        {/* 검색 결과는 잠깐 보이는 목록이라 옅은 면에 두고, 내 설정(아래 카드)과 구분한다. */}
        {search && (
          <div className={`panel card-pad ${styles.box}`}>
            <p className={styles.boxTitle}>
              검색 결과 <span className="num">{search.total}</span>개
            </p>
            {search.results.length === 0 ? (
              <p className={styles.state}>&apos;{search.query}&apos;이(가) 들어간 클러스터가 없어요.</p>
            ) : (
              <>
                <ul className="chip-group">
                  {search.results.map((item) => {
                    const added = draftIds.has(item.id);
                    return (
                      <li key={item.id}>
                        <button
                          type="button"
                          className={`chip chip-outline ${styles.cluster}`}
                          aria-pressed={!added && selectedResults.has(item.id)}
                          disabled={added}
                          title={added ? "이미 설정에 있어요" : undefined}
                          draggable={!added && ready}
                          onDragStart={(event) => startDrag(event, { from: "result", item })}
                          onDragEnd={endDrag}
                          onClick={() => setSelectedResults((previous) => toggle(previous, item.id))}
                        >
                          <Icon name={added ? "check" : "grip"} size={14} />
                          {item.name}
                        </button>
                      </li>
                    );
                  })}
                </ul>
                {search.hasNext && (
                  <button
                    type="button"
                    className={`btn btn-soft btn-sm btn-pill ${styles.more}`}
                    disabled={searching}
                    onClick={() => fetchResults(search.query, search.page + 1)}
                  >
                    {searching ? "불러오는 중…" : "결과 더 보기"}
                  </button>
                )}
                <p className={styles.hint}>
                  <Icon name="info" size={14} strokeWidth={2} />
                  아래 설정으로 끌어 놓거나, 눌러서 고른 뒤 추가를 누르세요
                </p>
              </>
            )}
          </div>
        )}
      </section>

      <section className={styles.section}>
        <h2 className={styles.title}>클러스터 설정</h2>
        {/* 설정은 누른 피드로 다시 계산된다(백엔드 UserClusterService 주석). 직접 고친 것이 바뀔 수 있음을 알린다 */}
        <p className={styles.desc}>
          피드에서 영상을 누르면 최근에 누른 영상으로 다시 계산돼요. 직접 넣은 클러스터가 빠지거나 지운 클러스터가 돌아올 수 있어요.
        </p>
        <form className={styles.toolbar} onSubmit={submitAdd}>
          <input
            type="text"
            name="cluster"
            aria-label="추가할 클러스터 이름"
            placeholder="추가할 클러스터 이름"
            maxLength={QUERY_MAX_LENGTH}
            value={name}
            onChange={(event) => setName(event.target.value)}
            className={`input input-sm ${styles.clusterInput}`}
          />
          <button
            type="submit"
            className="btn btn-secondary"
            disabled={!ready || adding || (pickedResults.length === 0 && !name.trim())}
          >
            <Icon name="plus" size={16} />
            추가
          </button>
          <button type="button" className="btn btn-danger" disabled={pickedSettingCount === 0} onClick={removeSelected}>
            <Icon name="trash" size={16} />
            삭제
          </button>
          <button
            type="button"
            className={`btn btn-primary ${styles.apply}`}
            disabled={!changed || applying}
            onClick={apply}
          >
            <Icon name="check" size={16} />
            {applying ? "적용하는 중…" : "적용"}
          </button>
        </form>
        {message && (
          <p
            role={message.tone === "error" ? "alert" : "status"}
            className={`${message.tone === "error" ? "text-danger" : "text-secondary"} ${styles.message}`}
          >
            {message.text}
          </p>
        )}

        <div
          ref={settingsRef}
          className={`card card-pad ${styles.box}`}
          data-drop-active={dropActive ? "" : undefined}
          onDragOver={dragOverSettings}
          onDragLeave={dragLeaveSettings}
          onDrop={dropOnSettings}
        >
          <p className={styles.boxTitle}>
            설정된 클러스터 <span className="num">{draft.length}</span>개
            {changed && <span className={styles.unsaved}>적용하지 않은 변경이 있어요</span>}
          </p>
          {loadFailed ? (
            <p className={`text-danger ${styles.state}`}>설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>
          ) : !ready ? (
            <p className={styles.state}>불러오는 중…</p>
          ) : draft.length === 0 ? (
            <p className={styles.state}>설정된 클러스터가 없어요. 위에서 검색해 추가해 보세요.</p>
          ) : (
            <>
              <ul className="chip-group">
                {draft.map((item) => (
                  <li key={item.id}>
                    <button
                      type="button"
                      className={`chip ${styles.cluster}`}
                      aria-pressed={selectedSettings.has(item.id)}
                      draggable
                      onDragStart={(event) => startDrag(event, { from: "setting", item })}
                      onDragEnd={endDrag}
                      onClick={() => setSelectedSettings((previous) => toggle(previous, item.id))}
                    >
                      <Icon name="grip" size={14} />
                      {item.name}
                    </button>
                  </li>
                ))}
              </ul>
              <p className={styles.hint}>
                <Icon name="info" size={14} strokeWidth={2} />
                상자 밖으로 끌어 놓거나, 눌러서 고른 뒤 삭제를 누르세요. 적용을 눌러야 저장돼요
              </p>
            </>
          )}

          {/* 검색 결과가 있을 때만 보인다. 상자 어디에 놓아도 추가된다 */}
          {ready && search && search.results.length > 0 && (
            <div className={`panel ${styles.dropzone}`}>
              <Icon name="plus" size={16} strokeWidth={2} />
              검색 결과를 여기에 끌어 추가
            </div>
          )}
        </div>
      </section>
    </>
  );
}
