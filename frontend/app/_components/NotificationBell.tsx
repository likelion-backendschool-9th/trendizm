"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import styles from "@/app/_components/NotificationBell.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 와이어프레임에는 없고 WBS 11.2·11.6(헤더 알림 UI)으로 만든다. 로그인했을 때만 SiteHeader가 그린다.
// - 🔔(종 아이콘) 옆에 안 읽은 알림 수를 보이고, 누르면 최근 알림 10개를 펼친다. 알림을 누르면 읽음 처리하고 관련 화면으로 간다
//   (관리자 조치 알림은 글이 숨겨졌거나 지워져 갈 곳이 없으므로 읽음 처리만 한다).
// - 안 읽은 수는 SSE(GET /api/notifications/stream)로 실시간으로 받는다. 서버는 수만 보내므로 목록은 펼칠 때 API로 부른다.
// - SSE가 끊기면 apiFetch로 수를 한 번 다시 불러 토큰을 재발급받고(EventSource는 재발급을 못 한다) 다시 연결한다.
//   그 요청이 401이면 로그아웃된 것이라 연결을 멈춘다. 401만 계속 반복해서 재연결하지 않게 하려는 것이다.
// - 탭이 많아 서버가 이 연결을 밀어내면("evicted") 다시 연결하지 않는다. 다시 연결하면 다른 탭을 밀어내고,
//   그 탭이 또 다시 연결하는 일이 반복된다. 이 탭을 다시 보면(visibilitychange) 그때 연결한다.

/** GET /api/notifications의 한 줄 (backend NotificationsResponse) */
type NotificationItem = {
  id: number;
  /**
   * "meme-vote"(내 해석에 동의), "meme-interpretation"(내 문서에 새 해석),
   * "meme-hidden"·"interpretation-hidden"·"comment-deleted"(관리자가 내 글을 숨김·삭제),
   * "item-question-hidden"·"item-recommendation-hidden"·"rating-review-hidden"(관리자가 아이템·평점 글을 숨김),
   * "item-recommendation"·"item-comment"·"item-reply"·"item-unlocked"(내 질문·댓글·추천에 일어난 일),
   * "accuse-reached"(관리자에게: 신고가 쌓임), "accuse-auto-hidden"(관리자에게: 신고 누적으로 자동 숨김)
   */
  type: string;
  /** 신고 알림은 null */
  memeId: number | null;
  /** 해석 관련 알림이 아니면 null */
  interpretationId: number | null;
  /** 관리자 조치·신고 대상 id, 아이템 활동 알림은 질문 글 id. 밈 알림은 null */
  targetId: number | null;
  /** 밈 알림은 밈 단어, 관리자 조치 알림은 사유 이름, 신고 알림은 대상 이름, 아이템 활동 알림은 질문 제목 */
  subject: string;
  count: number;
  message: string;
  read: boolean;
  occurredAt: string;
};

type NotificationPage = { content: NotificationItem[]; page: number; hasNext: boolean };
type UnreadCount = { count: number };

const STREAM_PATH = "/api/notifications/stream";
const LIST_SIZE = 10;
/** 다시 연결할 때 기다리는 시간. 실패가 이어지면 두 배씩 늘려 최대 1분 */
const RETRY_MIN_MS = 2_000;
const RETRY_MAX_MS = 60_000;
/**
 * 기다리는 시간에 무작위로 더 붙이는 비율(최대 50%, 그래서 가장 길면 1분 30초).
 * 백엔드가 다시 시작되면 모든 탭이 동시에 끊긴다. 간격이 같으면 탭들이 한꺼번에 재발급·재연결하므로 시각을 흩어 놓는다
 */
const RETRY_JITTER = 0.5;

/** 누르면 질문 글로 가는 아이템 알림 */
const ITEM_ACTIVITY_TYPES = new Set(["item-recommendation", "item-comment", "item-reply", "item-unlocked"]);

/**
 * 알림을 누르면 갈 화면. 갈 곳이 없으면 null. 밈 화면 주소(/lookup/[slug]/[id])의 slug는 밈 단어다.
 * 주소 규칙을 백엔드에 두지 않고 여기서 만든다. 밈 화면 주소가 바뀌면 여기만 고친다.
 * - 관리자 조치 알림(숨김·삭제)은 글을 볼 수 없으므로 이동하지 않는다.
 * - 아이템 활동 알림(추천·댓글·답글·잠금 해제)은 그 질문 글(/item/[id])로 간다. targetId가 질문 글 id다.
 * - 신고 알림은 신고 내역 화면(/admin/accuses)의 그 대상이 있는 탭·필터로 간다(ACCUSE_TABS).
 *   자동 숨김 알림은 신고가 "자동 숨김"으로 닫혀 있으므로 처리됨(status=closed) 목록으로 간다.
 *   알림 id(notification)도 주소에 넣는다. 이미 같은 탭·필터를 보고 있어도 주소가 달라져 목록을 다시 불러온다.
 */
function notificationHref(item: NotificationItem): string | null {
  if (item.type === "meme-vote" || item.type === "meme-interpretation") {
    return `/lookup/${encodeURIComponent(item.subject)}/${item.interpretationId}`;
  }
  if (ITEM_ACTIVITY_TYPES.has(item.type) && item.targetId !== null) {
    return `/item/${item.targetId}`;
  }
  if (item.type === "accuse-reached" || item.type === "accuse-auto-hidden") {
    const params = new URLSearchParams({ ...ACCUSE_TABS[item.subject], notification: String(item.id) });
    if (item.type === "accuse-auto-hidden") {
      params.set("status", "closed");
    }
    return `/admin/accuses?${params}`;
  }
  return null;
}

/**
 * 신고 알림의 대상 이름(subject) → 신고 내역 화면의 탭(tab)·필터(filter). 값은 admin/accuses/_lib/types.ts의 TABS와 같다.
 * 대상 이름은 백엔드 AccuseNotificationListener.TARGET_LABELS에서 온다. 거기에 새 대상이 생기면 여기도 추가한다.
 * 없는 이름(예: "게시물")이면 기본 탭(게시물 전체)으로 간다.
 */
const ACCUSE_TABS: Record<string, { tab: string; filter: string }> = {
  "밈 문서": { tab: "post", filter: "meme" },
  "밈 해석": { tab: "post", filter: "meme" },
  "아이템 질문 글": { tab: "post", filter: "item" },
  "추천 아이템": { tab: "post", filter: "item" },
  "평점 후기": { tab: "post", filter: "rating" },
  "밈 댓글": { tab: "comment", filter: "meme" },
  "아이템 댓글": { tab: "comment", filter: "item" },
};

/** "방금 전", "5분 전", "3시간 전", "2일 전", 그 이상은 날짜 */
function timeAgo(iso: string, now: number): string {
  const minutes = Math.floor((now - new Date(iso).getTime()) / 60_000);
  if (minutes < 1) return "방금 전";
  if (minutes < 60) return `${minutes}분 전`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}시간 전`;
  const days = Math.floor(hours / 24);
  if (days < 7) return `${days}일 전`;
  return new Date(iso).toLocaleDateString("ko-KR");
}

/** 안 읽은 알림 수와, SSE로 값을 받을 때마다 1씩 오르는 version */
export type UnreadState = {
  /** null: 아직 모름(숫자를 그리지 않는다) */
  count: number | null;
  /**
   * 같은 해석의 동의는 알림 하나로 묶여서 안 읽은 수가 그대로일 수 있다("동의 3개" → "동의 4개").
   * 그래도 서버는 이벤트를 보내므로, 펼친 목록은 수 대신 이 값이 바뀔 때 다시 불러온다.
   */
  version: number;
};

/**
 * 안 읽은 알림 수. SSE로 받고, 끊기면 재발급을 거쳐 다시 연결한다.
 * 헤더(SiteHeader)에서 한 번만 부르고 값을 알림 버튼(데스크톱·모바일)에 넘긴다. 버튼마다 부르면 탭 하나가 연결을 2개 연다.
 * - 연결마다 지역 변수(current)로 닫는다. 공유 변수(source)는 "지금 살아 있는 연결"을 가리킬 때만 쓴다.
 * - 다시 연결하는 중(refreshing)이거나 이미 연결돼 있으면 또 연결하지 않는다. 재연결을 기다리는 동안 탭을 오가도
 *   연결이 하나만 남는다.
 * - 처음 연결이 실패하면(페이지를 열 때 토큰이 이미 만료된 경우 등) 기다리지 않고 바로 재발급 후 다시 연결한다.
 * @param enabled 로그인했을 때만 true. false면 연결하지 않는다
 */
export function useUnreadCount(enabled: boolean): UnreadState {
  const [state, setState] = useState<UnreadState>({ count: null, version: 0 });

  useEffect(() => {
    if (!enabled) return;
    let source: EventSource | null = null;
    let retryTimer: ReturnType<typeof setTimeout> | undefined;
    let retryDelay = RETRY_MIN_MS;
    let firstAttempt = true;
    let refreshing = false;
    let stopped = false;

    function receive(count: number) {
      setState((previous) => ({ count, version: previous.version + 1 }));
    }

    function connect() {
      if (stopped || source !== null) return;
      const current = new EventSource(STREAM_PATH);
      source = current;
      current.addEventListener("unread-count", (event) => {
        retryDelay = RETRY_MIN_MS;
        receive((JSON.parse((event as MessageEvent<string>).data) as UnreadCount).count);
      });
      current.addEventListener("evicted", () => {
        current.close();
        if (source === current) source = null;
      });
      // 끊기면 브라우저의 자동 재연결 대신 직접 다시 연결한다(그 사이에 토큰 재발급을 넣기 위해)
      current.onerror = () => {
        current.close();
        if (source !== current) return;
        source = null;
        scheduleReconnect(firstAttempt ? 0 : retryDelay);
        firstAttempt = false;
      };
    }

    function scheduleReconnect(delay: number) {
      if (stopped || retryTimer !== undefined) return;
      retryTimer = setTimeout(() => {
        retryTimer = undefined;
        void refreshThenConnect();
      }, delay * (1 + Math.random() * RETRY_JITTER));
      retryDelay = Math.min(retryDelay * 2, RETRY_MAX_MS);
    }

    async function refreshThenConnect() {
      if (stopped || refreshing || source !== null) return;
      refreshing = true;
      try {
        // 401이면 apiFetch가 재발급을 시도한다. 그래도 401이면 로그아웃된 것이라 멈춘다
        const latest = await apiFetch<UnreadCount>("/api/notifications/unread-count", {
          redirectOnUnauthorized: false,
        });
        if (stopped) return;
        receive(latest.count);
        connect();
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          stopped = true;
          return;
        }
        scheduleReconnect(retryDelay);
      } finally {
        refreshing = false;
      }
    }

    // 다른 탭에 있다가 돌아왔을 때 끊겨 있으면(밀려난 경우 포함) 바로 다시 연결한다
    function onVisible() {
      if (document.visibilityState === "visible" && !stopped && source === null && !refreshing) {
        clearTimeout(retryTimer);
        retryTimer = undefined;
        void refreshThenConnect();
      }
    }

    connect();
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      stopped = true;
      clearTimeout(retryTimer);
      source?.close();
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [enabled]);

  return state;
}

/** 알림 버튼과 펼친 알림 목록. 안 읽은 수(unread)는 헤더가 useUnreadCount로 받아 넘긴다 */
export default function NotificationBell({ unread }: { unread: UnreadState }) {
  const router = useRouter();
  const unreadCount = unread.count;
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<NotificationItem[] | null>(null);
  /** 목록을 불러온 시각. "5분 전" 같은 표시의 기준이다 */
  const [loadedAt, setLoadedAt] = useState(0);
  const [error, setError] = useState(false);
  /** 그다음 페이지가 있는지. 목록 끝의 [더 보기]로 10개씩 이어 붙인다(#269) */
  const [hasNext, setHasNext] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreError, setMoreError] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  /**
   * 마지막으로 받은 페이지와, 목록을 첫 10개로 다시 채울 때마다 오르는 번호. 화면에 그리지 않아 ref로 둔다.
   * [더 보기]를 기다리는 사이 목록이 첫 10개로 돌아갔으면(번호가 바뀜) 늦게 온 응답을 버린다. 붙이면 중간 알림이 빠진다
   */
  const cursor = useRef({ generation: 0, page: 0 });
  /** 지금 보이는 목록. 새 알림을 맨 위에 끼워 넣을지 정할 때 읽는다 */
  const itemsRef = useRef<NotificationItem[] | null>(null);
  /** [더 보기]로 붙인 뒤 초점을 옮길 알림(새로 붙은 첫 알림). 버튼이 사라져도 키보드로 이어서 읽게 한다 */
  const focusAfterLoad = useRef<number | null>(null);
  const listRef = useRef<HTMLUListElement>(null);

  useEffect(() => {
    itemsRef.current = items;
    const id = focusAfterLoad.current;
    if (id !== null) {
      focusAfterLoad.current = null;
      listRef.current?.querySelector<HTMLButtonElement>(`[data-id="${id}"]`)?.focus();
    }
  }, [items]);

  /** 창을 닫는다. 다시 열면 처음 10개부터 새로 받도록 목록과 페이지를 비운다 */
  function closePanel() {
    setOpen(false);
    setItems(null);
    setHasNext(false);
    setMoreError(false);
    cursor.current = { generation: cursor.current.generation + 1, page: 0 };
  }

  // 펼칠 때, 그리고 펼친 채로 새 알림이 오면(SSE를 받을 때마다 version이 오른다) 첫 페이지를 부른다.
  // [더 보기]로 지난 알림을 읽던 중이면 받은 첫 페이지를 맨 위에 두고, 이미 보이던 알림은 같은 id만 빼고 그 아래에 남겨
  // 읽던 자리를 지킨다. 새 알림만 끼워 넣으면 안 된다. 같은 해석의 동의는 새 알림을 만들지 않고 이미 있는 알림의
  // 수·시각을 바꿔 맨 위로 올리므로(백엔드 refreshUnreadByTypeName), 그 알림이 예전 자리·예전 수로 남는다(#291).
  // 새 알림이 10개를 넘어 이어지지 않으면(겹치는 알림이 없음) 중간이 빌 수 있어 첫 10개로 다시 채운다
  useEffect(() => {
    if (!open) return;
    let active = true;
    apiFetch<NotificationPage>(`/api/notifications?page=0&size=${LIST_SIZE}`)
      .then((first) => {
        if (!active) return;
        setLoadedAt(Date.now());
        setError(false);
        const current = itemsRef.current;
        if (current && cursor.current.page > 0) {
          const firstIds = new Set(first.content.map((item) => item.id));
          const rest = current.filter((item) => !firstIds.has(item.id));
          if (rest.length < current.length) {
            setItems([...first.content, ...rest]);
            return;
          }
        }
        cursor.current = { generation: cursor.current.generation + 1, page: 0 };
        setItems(first.content);
        setHasNext(first.hasNext);
        setMoreError(false);
      })
      .catch(() => active && setError(true));
    return () => {
      active = false;
    };
  }, [open, unread.version]);

  // 바깥을 누르거나 Esc를 누르면 닫는다
  useEffect(() => {
    if (!open) return;
    function onPointerDown(event: PointerEvent) {
      if (!containerRef.current?.contains(event.target as Node)) {
        closePanel();
      }
    }
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        closePanel();
      }
    }
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [open]);

  /**
   * 다음 10개를 이어 붙이고, 새로 붙은 첫 알림으로 초점을 옮긴다.
   * 그사이 새 알림이 와서 한 칸씩 밀렸으면 이미 보이는 알림은 빼고 붙인다
   */
  function loadMore() {
    // 버튼을 disabled로 끄면 키보드 초점이 페이지 처음으로 빠져서, aria-disabled로 알리고 여기서 막는다
    if (loadingMore) return;
    const { generation, page } = cursor.current;
    setLoadingMore(true);
    setMoreError(false);
    apiFetch<NotificationPage>(`/api/notifications?page=${page + 1}&size=${LIST_SIZE}`)
      .then((next) => {
        // 기다리는 사이 첫 10개로 돌아갔으면 붙이지 않는다(붙이면 중간 알림이 빠진다). 버튼이 다시 "더 보기"가 된다
        if (cursor.current.generation !== generation) return;
        cursor.current.page = next.page;
        const current = itemsRef.current ?? [];
        const shown = new Set(current.map((item) => item.id));
        const added = next.content.filter((item) => !shown.has(item.id));
        focusAfterLoad.current = added[0]?.id ?? null;
        setItems([...current, ...added]);
        setHasNext(next.hasNext);
      })
      .catch(() => {
        if (cursor.current.generation === generation) setMoreError(true);
      })
      .finally(() => setLoadingMore(false));
  }

  function openNotification(item: NotificationItem) {
    closePanel();
    if (!item.read) {
      // 읽음 처리를 기다리지 않고 바로 이동한다(서버가 느려도 이동은 바로). 실패해도 이동은 하고,
      // 로그인 화면으로 보내지 않는다. 안 읽은 수는 읽음 처리가 끝나면 서버가 SSE로 다시 보내 준다
      void apiFetch(`/api/notifications/${item.id}/read`, { method: "PATCH", redirectOnUnauthorized: false }).catch(
        () => {},
      );
    }
    const href = notificationHref(item);
    if (href) {
      router.push(href);
    }
  }

  const badge = unreadCount === null || unreadCount === 0 ? null : unreadCount > 99 ? "99+" : String(unreadCount);

  return (
    <div ref={containerRef} className={styles.root}>
      <button
        type="button"
        className={`btn btn-ghost btn-icon btn-pill ${styles.trigger}`}
        aria-label={badge ? `알림, 안 읽은 알림 ${unreadCount}개` : "알림"}
        aria-haspopup="true"
        aria-expanded={open}
        onClick={() => (open ? closePanel() : setOpen(true))}
      >
        <Icon name="bell" />
        {badge && (
          <span aria-hidden="true" className={`num ${styles.count}`}>
            {badge}
          </span>
        )}
      </button>

      {open && (
        <div role="region" aria-label="알림 목록" className={`popover ${styles.panel}`}>
          <p className={styles.title}>알림</p>
          {error ? (
            <p className={`text-danger ${styles.status}`}>알림을 불러오지 못했습니다.</p>
          ) : items === null ? (
            <p className={styles.status}>불러오는 중…</p>
          ) : items.length === 0 ? (
            <p className={styles.status}>알림이 없습니다.</p>
          ) : (
            <ul ref={listRef} className={styles.list}>
              {items.map((item) => (
                <li key={item.id}>
                  <button
                    type="button"
                    className={styles.item}
                    data-id={item.id}
                    data-unread={item.read ? undefined : ""}
                    onClick={() => openNotification(item)}
                  >
                    <span aria-hidden="true" className={styles.dot} />
                    <span className={styles.text}>
                      <span className={styles.message}>
                        {item.read ? null : <span className="sr-only">안 읽음: </span>}
                        {item.message}
                      </span>
                      <span className={styles.time}>{timeAgo(item.occurredAt, loadedAt)}</span>
                    </span>
                  </button>
                </li>
              ))}
              {hasNext && (
                <li className={styles.more}>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={loadMore}
                    aria-disabled={loadingMore || undefined}
                  >
                    {loadingMore ? "불러오는 중…" : moreError ? "다시 시도" : "더 보기"}
                  </button>
                  {/* 오류 안내는 role="alert"(STYLEGUIDE.md) */}
                  {moreError && (
                    <span role="alert" className="sr-only">
                      알림을 더 불러오지 못했습니다.
                    </span>
                  )}
                </li>
              )}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
