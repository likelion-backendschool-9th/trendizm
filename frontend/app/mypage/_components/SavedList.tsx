"use client";

import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import SavedContentCard, {
  SAVED_TYPE_LABELS,
  type SavedContent,
  type SavedType,
} from "@/app/mypage/_components/SavedContentCard";
import styles from "@/app/mypage/saved/page.module.css";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toApiPage, type PageResponse } from "@/lib/api/types";

// 저장한 콘텐츠 목록(#229). GET /api/saves/me?type=&page=&size= 를 부른다(최근 저장한 순).
// 걸러 보기(?type=)와 페이지(?page=)는 주소에 둔다. 저장 해제는 각 콘텐츠의 /saved 주소에 DELETE를 보낸다.
// 밈 저장 버튼은 2차에 붙인다(#229). 그때까지 "밈" 걸러 보기는 두지 않고, 밈은 "전체"에서만 보인다.

const PAGE_SIZE = 10;

const FILTERS: { slug: SavedType | null; label: string }[] = [
  { slug: null, label: "전체" },
  { slug: "item", label: SAVED_TYPE_LABELS.item },
  { slug: "rating", label: SAVED_TYPE_LABELS.rating },
];

/** 저장 해제 주소. 저장 버튼(components/SaveButton)과 같은 주소다 */
function savePath(content: SavedContent): string {
  switch (content.type) {
    case "item":
      return `/api/items/${content.targetId}/saved`;
    case "rating":
      return `/api/ratings/${content.targetId}/saved`;
    case "meme":
      return `/api/lookup/memes/${content.targetId}/saved`;
  }
}

export default function SavedList() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const filter = FILTERS.find((item) => item.slug === searchParams.get("type")) ?? FILTERS[0];
  const page = toApiPage(searchParams.get("page"));
  /** 지금 걸러 보기·페이지. 받은 목록이 이것과 다르면(바꾸는 중이면) 이전 목록 대신 "불러오는 중"을 보인다 */
  const requestKey = `${filter.slug ?? "all"}:${page}`;

  const [loaded, setLoaded] = useState<{ key: string; saves: PageResponse<SavedContent> } | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  /** 해제하면 올려서 목록을 다시 받는다(개수·페이지가 바뀌므로) */
  const [reloadKey, setReloadKey] = useState(0);
  /** 해제 중인 줄 */
  const [removing, setRemoving] = useState<number | null>(null);
  /** 해제에 실패했을 때 목록 위에 띄우는 안내. 목록은 그대로 둔다 */
  const [removeError, setRemoveError] = useState<string | null>(null);
  const saves = loaded?.key === requestKey ? loaded.saves : null;

  useEffect(() => {
    let cancelled = false;
    const query = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (filter.slug) query.set("type", filter.slug);
    apiFetch<PageResponse<SavedContent>>(`/api/saves/me?${query}`)
      .then((response) => {
        if (cancelled) return;
        // 마지막 페이지의 마지막 줄을 해제했거나 없는 페이지로 들어왔으면, 남은 마지막 페이지로 옮긴다
        if (response.content.length === 0 && page > 0) {
          const next = new URLSearchParams(searchParams.toString());
          if (response.totalPages > 1) next.set("page", String(response.totalPages));
          else next.delete("page");
          const rest = next.toString();
          router.replace(rest ? `${pathname}?${rest}` : pathname, { scroll: false });
          return;
        }
        setLoaded({ key: requestKey, saves: response });
        setLoadError(null);
      })
      .catch((error) => {
        // 401이면 apiFetch가 로그인 화면으로 보낸다
        if (!cancelled && !(error instanceof ApiError && error.status === 401)) {
          setLoadError("저장한 콘텐츠를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [filter.slug, page, reloadKey, requestKey, pathname, router, searchParams]);

  async function remove(content: SavedContent) {
    setRemoving(content.id);
    setRemoveError(null);
    try {
      await apiFetch(savePath(content), { method: "DELETE" });
      setReloadKey((key) => key + 1);
    } catch (error) {
      // 목록은 그대로 두고 안내만 띄운다. 다시 누르면 다시 시도한다(401이면 apiFetch가 로그인 화면으로 보낸다)
      if (!(error instanceof ApiError && error.status === 401)) {
        setRemoveError("저장을 해제하지 못했어요. 잠시 후 다시 시도해 주세요.");
      }
    } finally {
      setRemoving(null);
    }
  }

  const start = saves ? saves.page * saves.size + 1 : 0;
  const end = saves ? saves.page * saves.size + saves.content.length : 0;

  return (
    <section className={styles.listSection}>
      <header className={styles.listHead}>
        <h2 className="section-title">저장 목록</h2>
        {saves && <p className={`num ${styles.count}`}>{saves.totalElements}개</p>}
      </header>
      <nav aria-label="종류" className={`chip-scroll ${styles.filters}`}>
        {FILTERS.map((item) => (
          <Link
            key={item.label}
            href={item.slug ? `${pathname}?type=${item.slug}` : pathname}
            aria-current={item.slug === filter.slug ? "page" : undefined}
            className="chip"
            scroll={false}
          >
            {item.label}
          </Link>
        ))}
      </nav>

      {removeError && (
        <p role="alert" className={`notice notice-danger ${styles.removeError}`}>
          {removeError}
        </p>
      )}
      {loadError ? (
        <p role="alert" className="notice notice-danger">
          {loadError}
        </p>
      ) : saves === null ? (
        <p className="empty">불러오는 중...</p>
      ) : saves.content.length === 0 ? (
        <div className={`card ${styles.state}`}>
          <p>
            아직 저장한 {filter.slug ? `${filter.label} ` : ""}콘텐츠가 없어요. 글에서{" "}
            <Icon name="bookmark" size={14} strokeWidth={2} /> 저장을 누르면 여기에 모여요.
          </p>
        </div>
      ) : (
        <div className={`card list-divided ${styles.list}`}>
          {saves.content.map((content) => (
            <SavedContentCard
              key={content.id}
              content={content}
              action={
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  disabled={removing === content.id}
                  onClick={() => remove(content)}
                >
                  <Icon name="bookmark-fill" size={14} />
                  저장 해제
                </button>
              }
            />
          ))}
        </div>
      )}

      {saves !== null && saves.content.length > 0 && (
        <p className={`num ${styles.range}`}>
          {start}–{end} / {saves.totalElements}개
        </p>
      )}
      {saves !== null && saves.totalPages > 1 && (
        <Pagination currentPage={saves.page + 1} totalPages={saves.totalPages} />
      )}
    </section>
  );
}
