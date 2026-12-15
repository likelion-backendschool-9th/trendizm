"use client";

import { useLayoutEffect, useRef, useState, type DragEvent, type FormEvent } from "react";
import styles from "@/app/admin/ranking/_components/RankingBoardEditor.module.css";
import { THUMBNAIL_TYPES, errorMessages, thumbnailFileError, type LinkPatch } from "@/app/admin/ranking/_lib/api";
import {
  KEYWORD_MAX_LENGTH,
  LINK_TITLE_MAX_LENGTH,
  LINK_URL_MAX_LENGTH,
  SLOT_COUNT,
  emptyTarget,
  hasEmptySlot,
  insertOutside,
  isEmptySlot,
  linkEditChanged,
  linkUrlError,
  moveItem,
  newLink,
  removeSlot,
  replaceSlot,
  singleLine,
  validateSlots,
  type BoardLink,
  type BoardSlot,
  type LinkEdit,
} from "@/app/admin/ranking/_lib/board";
import Icon from "@/components/Icon";
import Modal from "@/components/Modal";

/** 순위판에서 숫자를 포인트 색으로 보일 순위(1~3위). 순위 화면(RankingList)과 같다 */
const TOP_RANK = 3;

type RankingBoardEditorProps = {
  /** 편집 중인 줄 목록. 앞의 열 줄(1~10위)을 고치고, 그 뒤는 10위 밖의 순위다. 목록의 순서가 순위다 */
  slots: BoardSlot[];
  /** 적용하지 않은 변경이 있는지. 새 수집 일자를 쓰는 중이면 넣은 값이 하나라도 있는지 */
  dirty: boolean;
  /** 이 순위를 수집한 시각. 아직 수집 전이면 null. 새 수집 일자를 쓰는 중이면 추가를 누른 시각 */
  collectedAt: string | null;
  /**
   * 새 수집 일자를 쓰는 중이면 지금까지 수집돼 있던 것(편집판 아래에 한 줄로 보인다). 아니면 null.
   * 수집한 적이 없는 플랫폼·카테고리면 collectedAt이 null이다
   */
  previous: { collectedAt: string | null; rankCount: number } | null;
  /** '새 컬렉션 일자 추가'를 눌렀을 때. 빈 열 줄의 새 수집분을 시작한다 */
  onAddCollection: () => void;
  onChange: (slots: BoardSlot[]) => void;
  /** 링크 key → 링크 줄에서 고치고 아직 체크 버튼을 누르지 않은 값. 다른 카테고리를 보고 와도 남게 화면(page)이 기억한다 */
  linkEdits: Record<string, LinkEdit>;
  /** 링크 줄의 입력칸을 고치거나 썸네일을 골랐을 때. null이면 그 줄에서 고친 값을 지운다(링크를 뺄 때) */
  onEditLink: (linkKey: string, edit: LinkEdit | null) => void;
  /**
   * 링크 한 줄의 체크 버튼을 눌렀을 때. 그 링크의 제목·주소·썸네일을 바로 적용하고(저장된 링크면 서버에 저장),
   * 적용한 값을 돌려준다. 실패하면 던진다
   */
  onApplyLink: (linkKey: string, patch: LinkPatch) => Promise<LinkPatch>;
  /** 편집한 열 줄을 저장한다. 검사는 이 컴포넌트가 먼저 한다. 적용 안내에 덧붙일 문장을 돌려주고, 실패하면 던진다 */
  onApply: (slots: BoardSlot[]) => Promise<string[]>;
  /** 적용하지 않은 변경을 버린다. 새 수집 일자를 쓰는 중이면 그것을 버리고 수집한 순위로 돌아간다 */
  onRevert: () => void;
  /** 서버에서 다시 불러온다. 적용하지 않은 변경이 있으면 화면(page)이 버려도 되는지 먼저 묻는다 */
  onReload: () => void;
  /** 고른 이미지 파일의 미리보기 주소를 만든다 */
  onPreview: (file: File) => string;
};

type Notice =
  | { kind: "applied"; created: boolean; messages: string[] }
  | { kind: "errors"; messages: string[] };

/** 끌고 있는 링크: 그 링크가 든 순위 줄의 key와 순위 안의 순서(0부터). 링크는 같은 순위 안에서만 옮긴다 */
type LinkDrag = { slotKey: string; from: number };

// 가장 최근 스냅샷의 1~10위와 관련 링크를 한 화면에 펼쳐 놓고 고치는 편집판.
// - 접고 펴기: 줄 머리의 빈 곳이나 오른쪽 끝 화살표를 누르면 그 순위의 관련 링크를 접고 편다. 처음에는 모두 펴 둔다.
// - 순위 옮기기: 줄 왼쪽 손잡이를 끌어 다른 줄에 놓는다. 끌 수 없는 환경(터치, 키보드)에서는 ▲·▼ 버튼을 쓴다.
//   옮긴 줄은 새 자리로 미끄러져 들어가고, 밀리는 줄들도 제자리에서 새 자리로 움직인다(아래 move, useLayoutEffect).
// - 키워드: 줄 머리의 입력칸에서 고친다.
// - 순위 빼기: 뺀 줄 아래의 순위가 한 칸씩 올라오고, 맨 아래(10위)가 빈 줄이 된다(removeSlot). 빈 줄에는 새 키워드를 넣을 수 있다.
// - 10위 밖: 편집판 아래에 순위와 키워드만 목록으로 보인다(링크는 1~10위로 들어오면 보인다).
//   1~10위에 빈 줄이 있을 때만 목록의 키워드를 끌어다 1~10위의 줄에 놓을 수 있다. 놓은 자리에 링크와 함께 들어가고,
//   빈 줄 하나가 없어지며 그 사이의 줄이 한 칸씩 밀린다(insertOutside). 빈 줄이 없으면 끌 수 없다.
//   맨 아래쪽 빈 줄을 그대로 두고 적용하면 그 순위는 빈 채로 남는다(10위 밖이 올라와 채우지 않는다).
// - 링크: 한 줄에 하나씩(썸네일 · 제목과 주소 입력칸 · 적용 · 썸네일 바꾸기 · 썸네일 지우기 · 원본 열기 · 삭제) 세로로 놓고, 목록 끝의 버튼으로 추가.
// - 링크 순서: 링크 줄 왼쪽 손잡이(또는 썸네일)를 끌어 같은 순위의 다른 링크 줄에 놓거나, 썸네일 위의 ▲·▼ 버튼을 누른다.
//   순위 화면에도 이 순서로 보인다.
//   링크 줄도 순위 줄처럼 새 자리로 미끄러져 들어간다.
// 적용은 두 가지이고, 둘 다 서버에 저장한다.
// - 위쪽 '적용': 순위 옮기기·빼기, 키워드, 링크 추가·삭제·순서를 한꺼번에 저장한다(PUT /api/admin/rankings).
//   한 수집분에는 10위 밖의 순위도 저장돼 있다. 순위를 빼면 그 순위가 지워지고, 끌어다 넣은 순위는 그 자리로 올라간다.
// - 링크 줄의 체크 버튼: 그 줄의 제목·주소·썸네일만 바로 저장한다(위쪽 '적용'을 기다리지 않는다).
//   아직 '적용'하지 않은 새 링크는 서버에 없어서 화면에만 넣어 두고, 위쪽 '적용'이 순위와 함께 저장한다.
// 저장하는 동안에는 편집판을 고칠 수 없다(inert).
// 새 수집 일자: 수집 시각 옆의 '새 컬렉션 일자 추가'를 누르면 빈 1~10위가 나오고, 수집돼 있던 것은 아래에 한 줄로 남는다.
// - 이때의 '적용'은 새 수집분으로 저장한다(POST /api/admin/rankings/new). 수집 시각은 서버가 저장한 시각으로 정한다.
// - '되돌리기'는 넣은 값이 있으면 버려도 되는지 묻고, 수집돼 있던 순위로 돌아간다.
export default function RankingBoardEditor({
  slots,
  dirty,
  collectedAt,
  previous,
  onAddCollection,
  onChange,
  linkEdits,
  onEditLink,
  onApplyLink,
  onApply,
  onRevert,
  onReload,
  onPreview,
}: RankingBoardEditorProps) {
  // 끌고 있는 줄과, 그 줄을 올려 둔 줄의 순서(0부터)
  const [dragIndex, setDragIndex] = useState<number | null>(null);
  const [overIndex, setOverIndex] = useState<number | null>(null);
  // 끌고 있는 10위 밖 순위(줄 목록의 순서, 10부터). 놓을 줄은 overIndex에 담는다
  const [outsideDrag, setOutsideDrag] = useState<number | null>(null);
  // 끌고 있는 링크와, 그 링크를 올려 둔 링크 줄의 순서(같은 순위 안, 0부터)
  const [linkDrag, setLinkDrag] = useState<LinkDrag | null>(null);
  const [linkOver, setLinkOver] = useState<number | null>(null);
  // 링크 추가 칸을 펼친 줄
  const [addingKey, setAddingKey] = useState<string | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  // 위쪽 '적용'으로 저장하는 중인지, 체크 버튼으로 저장 중인 링크 수.
  // 링크를 저장하는 동안 위쪽 '적용'을 누르면 예전 값으로 덮어쓸 수 있어서 둘 다 기다린다
  const [saving, setSaving] = useState(false);
  const [savingLinks, setSavingLinks] = useState(0);
  const busy = saving || savingLinks > 0;
  // 새 수집 일자를 쓰는 중인지
  const adding = previous !== null;
  // 되돌리기 확인 창
  const [confirmingRevert, setConfirmingRevert] = useState(false);
  // 접어 둔 줄의 key. 줄을 옮겨도 접힌 상태가 따라가도록 순서가 아니라 key로 기억한다
  const [collapsedKeys, setCollapsedKeys] = useState<ReadonlySet<string>>(new Set());
  // 고치는 열 줄(1~10위)과 그 아래 목록으로만 보이는 10위 밖 순위
  const shown = slots.slice(0, SLOT_COUNT);
  const outside = slots.slice(SLOT_COUNT);
  // 1~10위에 빈 줄이 있어야 10위 밖의 순위를 끌어다 넣을 수 있다
  const canInsert = hasEmptySlot(slots);
  const allCollapsed = shown.every((slot) => collapsedKeys.has(slot.key));

  // ── 순위·링크를 옮길 때의 움직임 ──
  // 줄의 순서가 바뀌면 브라우저는 새 자리에 바로 그린다. 옮기기 직전의 위치를 재 두었다가(measure), 다시 그린 직후
  // 각 줄을 예전 자리에 놓인 것처럼 옮겨 놓고 제자리로 돌아오게 해서(useLayoutEffect) 미끄러지는 것으로 보이게 한다.
  // 순위 줄과 링크 줄을 한 곳(rowElements)에 key로 모으고, 옮긴 묶음(순위 줄 전체 또는 한 순위의 링크 줄)만 잰다.
  // 순위 줄을 옮길 때 그 안의 링크 줄까지 재면 줄과 함께 한 번, 자기 몫으로 한 번 더 움직이기 때문이다.
  const rowElements = useRef(new Map<string, HTMLLIElement>());
  const beforeMoveRef = useRef<Map<string, number> | null>(null);
  const runningMovesRef = useRef<Animation[]>([]);
  // 방금 옮긴 줄(순위 또는 링크). 다른 줄 위로 지나가고 잠깐 짙은 면으로 보여, 어느 줄이 끼어들었는지 알 수 있게 한다
  const [movedKey, setMovedKey] = useState<string | null>(null);

  /** 줄(li)을 rowElements에 넣고, 사라지면 뺀다 */
  function register(key: string) {
    return (element: HTMLLIElement | null) => {
      if (!element) {
        return;
      }
      rowElements.current.set(key, element);
      return () => {
        rowElements.current.delete(key);
      };
    };
  }

  function measure(keys: string[]) {
    // 앞의 움직임이 끝나기 전에 또 옮기면, 움직이던 줄을 제자리에 놓고 잰다
    runningMovesRef.current.forEach((animation) => animation.cancel());
    runningMovesRef.current = [];
    const tops = new Map<string, number>();
    for (const key of keys) {
      const element = rowElements.current.get(key);
      if (element) {
        tops.set(key, element.getBoundingClientRect().top);
      }
    }
    beforeMoveRef.current = tops;
  }

  function move(from: number, to: number) {
    if (from === to || to < 0 || to >= shown.length) {
      return;
    }
    measure(shown.map((slot) => slot.key));
    setMovedKey(slots[from].key);
    change(moveItem(slots, from, to));
  }

  /** index 번째 순위를 뺀다. 아래 순위가 올라오며 미끄러지고, 10위가 빈 줄이 된다 */
  function remove(index: number) {
    if (addingKey === slots[index].key) {
      setAddingKey(null);
    }
    measure(shown.map((slot) => slot.key));
    change(removeSlot(slots, index));
  }

  /** from 번째(10위 밖) 순위를 to 자리에 넣는다. 밀리는 줄은 미끄러지고, 들어간 줄은 짙은 면으로 잠깐 보인다 */
  function insert(from: number, to: number) {
    const next = insertOutside(slots, from, to);
    if (next === slots) {
      return;
    }
    measure(shown.map((slot) => slot.key));
    setMovedKey(slots[from].key);
    change(next);
  }

  /** slotIndex 순위 안에서 from 번째 링크를 to 자리로 옮긴다 */
  function moveLink(slotIndex: number, from: number, to: number) {
    const slot = slots[slotIndex];
    if (from === to || to < 0 || to >= slot.links.length) {
      return;
    }
    measure(slot.links.map((link) => link.key));
    setMovedKey(slot.links[from].key);
    changeSlot(slotIndex, { ...slot, links: moveItem(slot.links, from, to) });
  }

  useLayoutEffect(() => {
    const before = beforeMoveRef.current;
    beforeMoveRef.current = null;
    // 움직임을 줄여 달라고 한 사용자에게는 바로 새 자리에 그린다(CSS 전환은 base.css가 끄지만 이 움직임은 스크립트라 직접 본다)
    if (!before || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      return;
    }
    before.forEach((top, key) => {
      const element = rowElements.current.get(key);
      const distance = element ? top - element.getBoundingClientRect().top : 0;
      if (!element || distance === 0) {
        return;
      }
      // 시간과 가속은 접고 펴기와 같은 토큰(--duration-slow, --ease)을 쓴다
      const style = getComputedStyle(element);
      runningMovesRef.current.push(
        element.animate([{ transform: `translateY(${distance}px)` }, { transform: "none" }], {
          duration: durationMs(style.getPropertyValue("--duration-slow")),
          easing: style.getPropertyValue("--ease").trim() || "ease",
        }),
      );
    });
  }, [slots]);

  function toggle(slotKey: string) {
    setCollapsedKeys((prev) => {
      const next = new Set(prev);
      if (!next.delete(slotKey)) {
        next.add(slotKey);
      }
      return next;
    });
  }

  // 고치기 시작하면 앞의 안내(적용했습니다, 오류 목록)는 지난 이야기라 지운다
  function change(next: BoardSlot[]) {
    setNotice(null);
    onChange(next);
  }

  function changeSlot(index: number, slot: BoardSlot) {
    change(replaceSlot(slots, index, slot));
  }

  async function apply() {
    const errors = validateSlots(slots);
    if (errors.length > 0) {
      setNotice({ kind: "errors", messages: errors });
      return;
    }
    // 아직 수집한 순위가 없는 곳에 처음 넣는 것도 새 수집분이다
    const created = adding || collectedAt === null;
    setNotice(null);
    setSaving(true);
    try {
      const messages = await onApply(slots);
      setNotice({ kind: "applied", created, messages });
    } catch (caught) {
      setNotice({ kind: "errors", messages: errorMessages(caught, "저장하지 못했습니다. 잠시 후 다시 시도해 주세요.") });
    } finally {
      setSaving(false);
    }
  }

  async function applyLink(linkKey: string, patch: LinkPatch): Promise<LinkPatch> {
    setSavingLinks((count) => count + 1);
    try {
      return await onApplyLink(linkKey, patch);
    } finally {
      setSavingLinks((count) => count - 1);
    }
  }

  function revert() {
    // 새 수집 일자에 넣은 값이 있으면 버려도 되는지 먼저 묻는다
    if (adding && dirty) {
      setConfirmingRevert(true);
      return;
    }
    setNotice(null);
    onRevert();
  }

  function drop(index: number) {
    if (dragIndex !== null) {
      move(dragIndex, index);
    } else if (outsideDrag !== null) {
      insert(outsideDrag, index);
    }
    setDragIndex(null);
    setOutsideDrag(null);
    setOverIndex(null);
  }

  /**
   * 이 줄 위에서 놓으면 끼워질 자리. 순위를 옮길 때는 아래로 옮기면 이 줄 다음, 위로 옮기면 이 줄 앞이다.
   * 10위 밖 순위를 넣을 때는 빈 줄이면 그 줄(into), 없앨 빈 줄이 아래에 있으면 이 줄 앞, 위에 있으면 이 줄 다음이다
   */
  function dropPosition(index: number): "before" | "after" | "into" | undefined {
    if (overIndex !== index) {
      return undefined;
    }
    if (dragIndex !== null) {
      return dragIndex === index ? undefined : dragIndex < index ? "after" : "before";
    }
    if (outsideDrag !== null) {
      const empty = emptyTarget(slots, index);
      return empty === -1 ? undefined : empty === index ? "into" : empty < index ? "after" : "before";
    }
    return undefined;
  }

  function endLinkDrag() {
    setLinkDrag(null);
    setLinkOver(null);
  }

  return (
    <div className={styles.editor}>
      <div className={styles.bar}>
        <div className={styles.barStart}>
          <p className={`num ${styles.collectedAt}`}>
            {collectedAt ? (
              <time dateTime={collectedAt}>{formatDateTime(collectedAt)} 수집</time>
            ) : (
              "아직 수집한 순위가 없습니다"
            )}
          </p>
          {/* 아직 수집한 순위가 없으면 빈 열 줄이 이미 보이므로 추가 버튼을 두지 않는다 */}
          {adding && <span className="badge badge-outline">새 수집 일자</span>}
          {!adding && collectedAt && (
            <button
              type="button"
              className="btn btn-sm btn-secondary"
              disabled={busy}
              onClick={() => {
                setNotice(null);
                onAddCollection();
              }}
            >
              <Icon name="plus" size={16} />새 컬렉션 일자 추가
            </button>
          )}
        </div>
        <div className={styles.barActions}>
          <button
            type="button"
            className="btn btn-sm btn-ghost"
            onClick={() => setCollapsedKeys(allCollapsed ? new Set() : new Set(shown.map((slot) => slot.key)))}
          >
            <Icon name={allCollapsed ? "chevron-down" : "chevron-up"} size={16} strokeWidth={2} />
            {allCollapsed ? "모두 펴기" : "모두 접기"}
          </button>
          <button type="button" className="btn btn-sm btn-ghost" disabled={busy} onClick={onReload}>
            <Icon name="refresh" size={16} />
            다시 불러오기
          </button>
          {/* 새 수집 일자를 쓰는 중에는 아무것도 넣지 않았어도 돌아갈 수 있게 켜 둔다 */}
          <button
            type="button"
            className="btn btn-sm btn-secondary"
            disabled={busy || (!dirty && !adding)}
            onClick={revert}
          >
            되돌리기
          </button>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            disabled={busy || !dirty}
            aria-busy={saving || undefined}
            onClick={apply}
          >
            <Icon name="check" size={16} />
            {saving ? "저장 중…" : "적용"}
          </button>
        </div>
      </div>

      {notice?.kind === "errors" && (
        <div role="alert" className="notice notice-danger">
          <Icon name="alert" size={18} className={styles.noticeIcon} />
          <ul className={styles.noticeList}>
            {notice.messages.map((message) => (
              <li key={message}>{message}</li>
            ))}
          </ul>
        </div>
      )}
      {notice?.kind === "applied" && (
        <div role="status" className="notice">
          <Icon name="info" size={18} className={styles.noticeIcon} />
          <ul className={styles.noticeList}>
            <li>
              {notice.created
                ? "새 수집분으로 저장했습니다. 이 수집분이 가장 최근 순위로 보입니다."
                : "저장했습니다. 순위 화면에 바로 반영됩니다."}
            </li>
            {notice.messages.map((message) => (
              <li key={message}>{message}</li>
            ))}
          </ul>
        </div>
      )}

      {/* 저장하는 동안에는 고칠 수 없게 한다. 저장이 끝나면 서버의 결과로 다시 그린다 */}
      <ol className={styles.slots} inert={saving} aria-busy={saving || undefined}>
        {shown.map((slot, index) => {
          const rank = index + 1;
          const empty = isEmptySlot(slot);
          const open = !collapsedKeys.has(slot.key);
          const bodyId = `ranking-slot-${slot.key}`;

          return (
            <li
              key={slot.key}
              ref={register(slot.key)}
              className={styles.slot}
              data-open={open ? "" : undefined}
              data-moved={movedKey === slot.key ? "" : undefined}
              // 옮긴 줄의 표시(.slot[data-moved]의 animation)가 끝나면 지운다. 줄 안쪽 요소의 animation은 세지 않는다
              onAnimationEnd={(event) => {
                if (event.target === event.currentTarget) {
                  setMovedKey(null);
                }
              }}
              data-dragging={dragIndex === index ? "" : undefined}
              data-drop={dropPosition(index)}
              onDragOver={(event) => {
                if (dragIndex === null && outsideDrag === null) {
                  return;
                }
                event.preventDefault();
                event.dataTransfer.dropEffect = "move";
                if (overIndex !== index) {
                  setOverIndex(index);
                }
              }}
              onDrop={(event) => {
                if (dragIndex === null && outsideDrag === null) {
                  return;
                }
                event.preventDefault();
                drop(index);
              }}
            >
              {/* 머리의 빈 곳을 눌러도 접고 편다. 입력칸·버튼·손잡이를 누른 것은 그 일만 한다. */}
              {/* 키보드와 스크린 리더는 오른쪽 끝의 화살표 버튼(aria-expanded)으로 접고 편다 */}
              <div
                className={styles.head}
                onClick={(event) => {
                  if (!(event.target as HTMLElement).closest("input, button, a, [draggable]")) {
                    toggle(slot.key);
                  }
                }}
              >
                {/* 줄 전체가 아니라 손잡이만 끌 수 있게 한다. 줄 전체를 끌 수 있게 하면 입력칸의 글자를 마우스로 고를 수 없다. */}
                <span
                  className={styles.grip}
                  draggable
                  title="끌어서 순위 옮기기"
                  onDragStart={(event: DragEvent<HTMLSpanElement>) => {
                    event.dataTransfer.effectAllowed = "move";
                    // 파이어폭스는 자료가 없으면 끌기를 시작하지 않는다
                    event.dataTransfer.setData("text/plain", slot.keyword);
                    const row = event.currentTarget.closest("li");
                    if (row) {
                      event.dataTransfer.setDragImage(row, 16, 16);
                    }
                    setDragIndex(index);
                  }}
                  onDragEnd={() => {
                    setDragIndex(null);
                    setOverIndex(null);
                  }}
                >
                  <Icon name="grip" size={18} />
                </span>
                <span className={`rank ${styles.rank}`} data-top={rank <= TOP_RANK ? "" : undefined}>
                  {rank}
                </span>

                <input
                  type="text"
                  className={`input input-sm ${styles.keywordInput}`}
                  aria-label={`${rank}위 키워드`}
                  placeholder="키워드를 넣어 주세요"
                  maxLength={KEYWORD_MAX_LENGTH}
                  value={slot.keyword}
                  onChange={(event) => changeSlot(index, { ...slot, keyword: event.target.value })}
                />
                {!slot.collected && (
                  <span className="badge badge-outline">{empty ? "빈 순위" : "직접 입력"}</span>
                )}
                {slot.links.length > 0 && (
                  <span className={`num ${styles.count}`}>링크 {slot.links.length}개</span>
                )}

                <div className={styles.headActions}>
                  <button
                    type="button"
                    className="btn btn-sm btn-icon btn-ghost"
                    aria-label={`${rank}위를 한 칸 위로`}
                    disabled={index === 0}
                    onClick={() => move(index, index - 1)}
                  >
                    <Icon name="caret-up" size={16} />
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-icon btn-ghost"
                    aria-label={`${rank}위를 한 칸 아래로`}
                    disabled={index === shown.length - 1}
                    onClick={() => move(index, index + 1)}
                  >
                    <Icon name="caret-down" size={16} />
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-danger"
                    aria-label={`${rank}위 빼기`}
                    disabled={empty}
                    onClick={() => remove(index)}
                  >
                    <Icon name="minus" size={16} />
                    빼기
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-icon btn-ghost"
                    aria-expanded={open}
                    aria-controls={bodyId}
                    aria-label={`${rank}위 관련 링크 ${open ? "접기" : "펴기"}`}
                    onClick={() => toggle(slot.key)}
                  >
                    <Icon name={open ? "chevron-up" : "chevron-down"} size={18} />
                  </button>
                </div>
              </div>

              {/* <details>는 접힌 내용을 바로 감춰 높이 전환을 걸 수 없어, 높이가 바뀌는 상자로 만든다(STYLEGUIDE 접고 펴는 카드) */}
              <div id={bodyId} className={styles.body}>
                <div className={styles.bodyInner}>
                  <ul className={styles.links}>
                    {slot.links.map((link, linkIndex) => {
                      // 이 순위의 링크를 끄는 중일 때만 링크 줄이 놓을 자리가 된다. 다른 순위의 링크는 받지 않는다
                      const linkDragHere = linkDrag?.slotKey === slot.key ? linkDrag : null;
                      return (
                        <LinkRow
                          key={link.key}
                          rowRef={register(link.key)}
                          link={link}
                          slot={slot}
                          index={linkIndex}
                          edit={linkEdits[link.key]}
                          onEdit={(edit) => {
                            setNotice(null);
                            onEditLink(link.key, edit);
                          }}
                          onApply={(patch) => applyLink(link.key, patch)}
                          onPreview={onPreview}
                          onRemove={() => {
                            onEditLink(link.key, null);
                            changeSlot(index, {
                              ...slot,
                              links: slot.links.filter((current) => current.key !== link.key),
                            });
                          }}
                          onMove={(to) => moveLink(index, linkIndex, to)}
                          moved={movedKey === link.key}
                          onMovedEnd={() => setMovedKey(null)}
                          dragging={linkDragHere?.from === linkIndex}
                          drop={
                            linkDragHere && linkOver === linkIndex && linkDragHere.from !== linkIndex
                              ? linkDragHere.from < linkIndex
                                ? "after"
                                : "before"
                              : undefined
                          }
                          onDragStart={() => setLinkDrag({ slotKey: slot.key, from: linkIndex })}
                          onDragEnd={endLinkDrag}
                          onDragOverRow={
                            linkDragHere
                              ? () => {
                                  if (linkOver !== linkIndex) {
                                    setLinkOver(linkIndex);
                                  }
                                }
                              : undefined
                          }
                          onDropRow={() => {
                            if (linkDragHere) {
                              moveLink(index, linkDragHere.from, linkIndex);
                            }
                            endLinkDrag();
                          }}
                        />
                      );
                    })}
                    <li>
                      <button
                        type="button"
                        className={styles.addRow}
                        aria-expanded={addingKey === slot.key}
                        onClick={() => setAddingKey(addingKey === slot.key ? null : slot.key)}
                      >
                        <Icon name="plus" size={16} />
                        링크 추가
                      </button>
                    </li>
                  </ul>

                  {addingKey === slot.key && (
                    <LinkForm
                      rank={rank}
                      slot={slot}
                      onAdd={(link) => {
                        changeSlot(index, { ...slot, links: [...slot.links, link] });
                        setAddingKey(null);
                      }}
                      onCancel={() => setAddingKey(null)}
                    />
                  )}
                </div>
              </div>
            </li>
          );
        })}
      </ol>

      {outside.length > 0 && (
        <section className={`panel ${styles.outside}`} aria-labelledby="ranking-outside-heading">
          <div className={styles.outsideHead}>
            <h3 id="ranking-outside-heading" className={styles.outsideTitle}>
              10위 밖 키워드
            </h3>
            <span className={`num ${styles.outsideMeta}`}>{outside.length}개</span>
          </div>
          <p className={styles.outsideDesc}>
            {canInsert
              ? "끌어다 1~10위의 원하는 줄에 놓으면 링크와 함께 그 자리에 들어갑니다. 빈 줄을 그대로 두고 적용하면 그 순위는 빈 채로 남습니다."
              : "1~10위에서 순위를 빼 빈 줄이 생기면, 여기서 키워드를 끌어다 원하는 자리에 넣을 수 있습니다."}
          </p>
          <ol className={styles.outsideList}>
            {outside.map((slot, index) => (
              <li
                key={slot.key}
                className={styles.outsideItem}
                draggable={canInsert}
                data-dragging={outsideDrag === SLOT_COUNT + index ? "" : undefined}
                title={canInsert ? "끌어서 1~10위에 넣기" : undefined}
                onDragStart={(event) => {
                  event.dataTransfer.effectAllowed = "move";
                  // 파이어폭스는 자료가 없으면 끌기를 시작하지 않는다
                  event.dataTransfer.setData("text/plain", slot.keyword);
                  setOutsideDrag(SLOT_COUNT + index);
                }}
                onDragEnd={() => {
                  setOutsideDrag(null);
                  setOverIndex(null);
                }}
              >
                {canInsert && <Icon name="grip" size={14} className={styles.outsideGrip} />}
                <span className={`num ${styles.outsideRank}`}>{SLOT_COUNT + index + 1}</span>
                <span className={styles.outsideKeyword} title={slot.keyword}>
                  {slot.keyword}
                </span>
              </li>
            ))}
          </ol>
        </section>
      )}

      {previous?.collectedAt && (
        <div className={`panel ${styles.previous}`}>
          <span className={styles.previousStart}>
            <span className="badge badge-ink">현재 컬렉션</span>
            <time dateTime={previous.collectedAt} className="num">
              {formatDateTime(previous.collectedAt)} 수집
            </time>
          </span>
          <span className={`num ${styles.previousMeta}`}>순위 {previous.rankCount}개</span>
        </div>
      )}

      <Modal
        open={confirmingRevert}
        onClose={() => setConfirmingRevert(false)}
        title="작성한 내용을 버릴까요?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setConfirmingRevert(false)}>
              계속 작성
            </button>
            <button
              type="button"
              className="btn btn-danger"
              onClick={() => {
                setConfirmingRevert(false);
                setNotice(null);
                onRevert();
              }}
            >
              버리고 되돌리기
            </button>
          </>
        }
      >
        {previous?.collectedAt
          ? `새 수집 일자에 넣은 순위와 링크가 모두 사라지고, ${formatDateTime(previous.collectedAt)} 수집분으로 돌아갑니다.`
          : "새 수집 일자에 넣은 순위와 링크가 모두 사라집니다."}
      </Modal>

    </div>
  );
}

type LinkRowProps = {
  /** 순서가 바뀔 때 미끄러지게 하려고 편집판이 줄(li)을 기억한다 */
  rowRef: (element: HTMLLIElement | null) => void;
  link: BoardLink;
  /** 이 링크가 든 순위. 같은 순위에 같은 주소가 있는지 볼 때 쓴다 */
  slot: BoardSlot;
  /** 순위 안의 순서(0부터) */
  index: number;
  /** 이 줄에서 고치고 아직 적용하지 않은 값. 없으면 링크의 값을 보인다 */
  edit: LinkEdit | undefined;
  onEdit: (edit: LinkEdit) => void;
  /** 적용한 값을 돌려준다. 실패하면 던진다 */
  onApply: (patch: LinkPatch) => Promise<LinkPatch>;
  onPreview: (file: File) => string;
  onRemove: () => void;
  /** 같은 순위 안에서 to 자리로 옮긴다(▲·▼) */
  onMove: (to: number) => void;
  /** 방금 옮긴 줄이면 true. 표시가 끝나면 onMovedEnd를 부른다 */
  moved: boolean;
  onMovedEnd: () => void;
  /** 끌고 있는 줄이면 true */
  dragging: boolean;
  /** 놓으면 끼워질 자리. 이 줄의 앞(before)이나 뒤(after) */
  drop: "before" | "after" | undefined;
  onDragStart: () => void;
  onDragEnd: () => void;
  /** 이 순위의 링크를 끄는 중일 때만 있다. 없으면 이 줄에 놓을 수 없다 */
  onDragOverRow: (() => void) | undefined;
  onDropRow: () => void;
};

// 관련 링크 한 줄: 썸네일(16:9, 순위 화면과 같은 비율) · 제목과 주소 입력칸 · 적용 · 썸네일 바꾸기 · 썸네일 지우기 · 원본 열기 · 삭제.
// 제목·주소·썸네일(바꾸기·지우기)은 고쳐도 이 줄에만 머물고(편집판의 linkEdits), 체크 버튼(또는 입력칸에서 Enter)을 눌러야 적용된다.
// 썸네일을 지우고 적용하면 서버가 저장한 파일도 지운다.
// 고친 것이 있는 줄은 체크 버튼이 짙게 바뀌어 아직 적용하지 않았음을 알린다.
// 순서는 왼쪽 손잡이나 썸네일을 끌어 같은 순위의 다른 링크 줄에 놓거나, 썸네일 왼쪽 위의 ▲·▼를 눌러 바꾼다.
// 순서는 위쪽 '적용'이 저장한다(체크 버튼과 상관없다).
function LinkRow({
  rowRef,
  link,
  slot,
  index,
  edit,
  onEdit,
  onApply,
  onPreview,
  onRemove,
  onMove,
  moved,
  onMovedEnd,
  dragging,
  drop,
  onDragStart,
  onDragEnd,
  onDragOverRow,
  onDropRow,
}: LinkRowProps) {
  // 제목은 게시물 캡션 전체라 줄바꿈이 섞여 있다. 한 줄 입력칸에 맞게 줄바꿈을 빈칸으로 바꿔 보인다
  const appliedTitle = singleLine(link.title);
  const title = edit?.title ?? appliedTitle;
  const url = edit?.url ?? link.url;
  const thumbnailUrl = edit ? edit.thumbnailUrl : link.thumbnailUrl;
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const errorId = `link-error-${link.key}`;
  const name = appliedTitle || "제목 없음";
  const changed = linkEditChanged(link, edit);
  const count = slot.links.length;
  // 링크가 하나뿐이면 옮길 곳이 없어 ▲·▼와 끌기를 두지 않는다
  const movable = count > 1;

  function update(patch: Partial<LinkEdit>) {
    onEdit({ title, url, thumbnailUrl, ...patch });
  }

  async function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!changed || saving) {
      return;
    }
    const trimmedUrl = url.trim();
    const urlError = linkUrlError(trimmedUrl, slot, link.key);
    if (urlError) {
      setError(urlError);
      return;
    }
    setError(null);
    setSaving(true);
    try {
      // 제목을 고치지 않았으면 원래 제목(줄바꿈 포함)을 그대로 보낸다. 주소만 고쳐도 캡션이 한 줄로 바뀌지 않게 한다
      const nextTitle = title.trim() === appliedTitle ? link.title : title.trim() || null;
      // 다 적용하면 편집판이 이 줄에서 고친 값을 지워, 줄은 저장한 링크의 값을 보인다
      await onApply({ title: nextTitle, url: trimmedUrl, thumbnailUrl });
    } catch (caught) {
      setError(errorMessages(caught, "저장하지 못했습니다. 잠시 후 다시 시도해 주세요.").join(" "));
    } finally {
      setSaving(false);
    }
  }

  function changeThumbnail(file: File | undefined) {
    if (!file) {
      return;
    }
    const fileError = thumbnailFileError(file);
    if (fileError) {
      setError(fileError);
      return;
    }
    setError(null);
    update({ thumbnailUrl: onPreview(file) });
  }

  function startDrag(event: DragEvent<HTMLElement>) {
    event.dataTransfer.effectAllowed = "move";
    // 파이어폭스는 자료가 없으면 끌기를 시작하지 않는다
    event.dataTransfer.setData("text/plain", link.url);
    const row = event.currentTarget.closest("li");
    if (row) {
      event.dataTransfer.setDragImage(row, 16, 16);
    }
    onDragStart();
  }

  return (
    <li
      ref={rowRef}
      className={styles.linkItem}
      data-moved={moved ? "" : undefined}
      // 옮긴 줄의 표시(.linkItem[data-moved]의 animation)가 끝나면 지운다. 줄 안쪽 요소의 animation은 세지 않는다
      onAnimationEnd={(event) => {
        if (event.target === event.currentTarget) {
          onMovedEnd();
        }
      }}
      data-dragging={dragging ? "" : undefined}
      data-drop={drop}
      onDragOver={(event) => {
        if (!onDragOverRow) {
          return;
        }
        event.preventDefault();
        event.dataTransfer.dropEffect = "move";
        onDragOverRow();
      }}
      onDrop={(event) => {
        if (!onDragOverRow) {
          return;
        }
        event.preventDefault();
        onDropRow();
      }}
    >
      <form noValidate onSubmit={apply} className={styles.link}>
        {/* 끄는 손잡이: 왼쪽 손잡이(순위 줄의 것과 같은 자리·모양)와 썸네일. 입력칸은 끌 수 없게 두어 글자를 마우스로 고를 수 있게 한다. */}
        {/* 링크가 하나뿐이면 손잡이를 감추되 자리는 남겨, 다른 순위의 링크 줄과 썸네일 위치를 맞춘다 */}
        <span
          className={styles.grip}
          draggable={movable}
          data-hidden={movable ? undefined : ""}
          title={movable ? "끌어서 링크 순서 바꾸기" : undefined}
          onDragStart={startDrag}
          onDragEnd={onDragEnd}
        >
          <Icon name="grip" size={18} />
        </span>
        <div
          className={styles.linkThumb}
          draggable={movable}
          data-movable={movable ? "" : undefined}
          title={movable ? "끌어서 링크 순서 바꾸기" : undefined}
          onDragStart={startDrag}
          onDragEnd={onDragEnd}
        >
          {/* 썸네일이 바뀌면 불러오기 실패 표시도 새로 판단하게 key로 다시 만든다 */}
          <Thumbnail key={thumbnailUrl} src={thumbnailUrl} />
          {movable && (
            <div className={styles.linkMove}>
              <button
                type="button"
                className={styles.linkMoveButton}
                aria-label={`링크를 한 칸 위로: ${name}`}
                title="한 칸 위로"
                disabled={index === 0 || saving}
                onClick={() => onMove(index - 1)}
              >
                <Icon name="caret-up" size={16} />
              </button>
              <button
                type="button"
                className={styles.linkMoveButton}
                aria-label={`링크를 한 칸 아래로: ${name}`}
                title="한 칸 아래로"
                disabled={index === count - 1 || saving}
                onClick={() => onMove(index + 1)}
              >
                <Icon name="caret-down" size={16} />
              </button>
            </div>
          )}
        </div>
        <div className={styles.linkFields}>
          <input
            type="text"
            className="input input-sm"
            aria-label={`링크 제목: ${name}`}
            placeholder="제목"
            maxLength={LINK_TITLE_MAX_LENGTH}
            value={title}
            // 저장하는 동안 고친 글자는 저장이 끝나면 서버의 값으로 덮이므로 막아 둔다
            readOnly={saving}
            onChange={(event) => update({ title: event.target.value })}
          />
          <input
            type="url"
            className={`input input-sm ${styles.linkUrl}`}
            aria-label={`링크 주소: ${name}`}
            placeholder="https://"
            maxLength={LINK_URL_MAX_LENGTH}
            value={url}
            readOnly={saving}
            aria-invalid={Boolean(error)}
            aria-describedby={error ? errorId : undefined}
            onChange={(event) => {
              update({ url: event.target.value });
              setError(null);
            }}
          />
          {error && (
            <span id={errorId} role="alert" className="field-error">
              {error}
            </span>
          )}
        </div>
        <div className={styles.linkActions}>
          <button
            type="submit"
            className={`btn btn-sm btn-icon ${changed ? "btn-primary" : "btn-secondary"}`}
            aria-label={`링크 적용: ${name}`}
            title={saving ? "저장 중" : changed ? "이 링크에 적용" : "고친 내용이 없습니다"}
            disabled={!changed || saving}
            aria-busy={saving || undefined}
          >
            <Icon name="check" size={16} strokeWidth={2} />
          </button>
          <button
            type="button"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`썸네일 바꾸기: ${name}`}
            title="썸네일 바꾸기"
            disabled={saving}
            onClick={() => fileInputRef.current?.click()}
          >
            <Icon name="image" size={16} />
          </button>
          {/* 바꾸기처럼 줄에만 담고 체크 버튼이 저장한다. 저장하면 서버가 파일도 지운다 */}
          <button
            type="button"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`썸네일 지우기: ${name}`}
            title={thumbnailUrl ? "썸네일 지우기" : "지울 썸네일이 없습니다"}
            disabled={!thumbnailUrl || saving}
            onClick={() => {
              setError(null);
              update({ thumbnailUrl: null });
            }}
          >
            <Icon name="image-off" size={16} />
          </button>
          {/* 적용된 주소로 연다. 입력칸에서 고치는 중인 주소는 검사 전이라 링크로 쓰지 않는다 */}
          <a
            href={link.url}
            target="_blank"
            rel="noopener noreferrer"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`원본 열기: ${name}`}
            title="원본 열기"
          >
            <Icon name="external" size={16} />
          </a>
          <button
            type="button"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`링크 삭제: ${name}`}
            title="링크 삭제('적용'을 눌러야 저장됩니다)"
            disabled={saving}
            onClick={onRemove}
          >
            <Icon name="trash" size={16} />
          </button>
        </div>
        <input
          ref={fileInputRef}
          type="file"
          accept={THUMBNAIL_TYPES.join(",")}
          hidden
          onChange={(event) => {
            changeThumbnail(event.target.files?.[0]);
            // 같은 파일을 다시 골라도 change가 불리게 비운다
            event.target.value = "";
          }}
        />
      </form>
    </li>
  );
}

// 썸네일 주소가 없거나 불러오지 못하면 회색 면에 그림 아이콘을 보여 준다(순위 화면의 RankingThumbnail과 같다).
function Thumbnail({ src }: { src: string | null }) {
  const [failed, setFailed] = useState(false);

  return (
    <span className="thumb ratio-16x9">
      {failed || !src ? (
        <Icon name="image" size={24} className={styles.thumbIcon} />
      ) : (
        // 저장한 파일(/images/thumbs/...), 예전 CDN 주소, 고른 파일의 미리보기(blob:)가 섞여 있어 next/image 대신 <img>를 쓴다
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={src}
          alt=""
          loading="lazy"
          draggable={false}
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
        />
      )}
    </span>
  );
}

type LinkFormProps = {
  rank: number;
  slot: BoardSlot;
  onAdd: (link: BoardLink) => void;
  onCancel: () => void;
};

// 링크 추가 입력. 주소는 꼭 넣고 제목은 비워 둘 수 있다. 썸네일은 추가한 뒤 그 줄의 '썸네일 바꾸기'로 넣는다.
function LinkForm({ rank, slot, onAdd, onCancel }: LinkFormProps) {
  const [url, setUrl] = useState("");
  const [title, setTitle] = useState("");
  const [error, setError] = useState<string | null>(null);
  const errorId = `link-url-error-${slot.key}`;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmedUrl = url.trim();
    const urlError = linkUrlError(trimmedUrl, slot);
    if (urlError) {
      setError(urlError);
      return;
    }
    onAdd(newLink(trimmedUrl, title.trim() || null));
  }

  return (
    <form noValidate onSubmit={submit} className={`panel ${styles.linkForm}`}>
      <label className={`field ${styles.linkFormUrl}`}>
        <span className="field-label">{rank}위에 넣을 링크 주소</span>
        <input
          type="url"
          className="input input-sm"
          placeholder="https://"
          maxLength={LINK_URL_MAX_LENGTH}
          value={url}
          // 펼치자마자 바로 붙여 넣을 수 있게 한다. 사용자가 '링크 추가'를 눌러서 연 칸이라 초점이 옮겨 가도 놀라지 않는다
          autoFocus
          aria-invalid={Boolean(error)}
          aria-describedby={error ? errorId : undefined}
          onChange={(event) => {
            setUrl(event.target.value);
            setError(null);
          }}
        />
        {error && (
          <span id={errorId} className="field-error">
            {error}
          </span>
        )}
      </label>
      <label className={`field ${styles.linkFormTitle}`}>
        <span className="field-label">제목 (선택)</span>
        <input
          type="text"
          className="input input-sm"
          maxLength={LINK_TITLE_MAX_LENGTH}
          value={title}
          onChange={(event) => setTitle(event.target.value)}
        />
      </label>
      <div className={styles.linkFormActions}>
        <button type="button" className="btn btn-secondary" onClick={onCancel}>
          취소
        </button>
        <button type="submit" className="btn btn-primary">
          추가
        </button>
      </div>
    </form>
  );
}

/**
 * CSS 시간 값을 밀리초로 바꾼다. 예: "320ms" → 320, ".32s" → 320. 읽을 수 없으면 320(--duration-slow의 값).
 * 토큰에는 320ms로 적혀 있어도 빌드 도구가 .32s로 줄여 놓기 때문에 단위를 보고 바꾼다
 */
function durationMs(value: string): number {
  const text = value.trim();
  const number = parseFloat(text);
  if (!Number.isFinite(number)) {
    return 320;
  }
  return text.endsWith("ms") ? number : number * 1000;
}

/** 2026-12-01T11:43:00 → 2026-12-01 11:43:00. 시간대 없는 시각이라 Date로 바꾸지 않고 글자만 바꾼다 */
function formatDateTime(value: string): string {
  return value.slice(0, 19).replace("T", " ");
}
