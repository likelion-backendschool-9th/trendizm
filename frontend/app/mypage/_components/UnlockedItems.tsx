"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import styles from "@/app/mypage/_components/UnlockedItems.module.css";
import { formatDate, formatPrice } from "@/app/item/_lib/format";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import type { PageResponse } from "@/lib/api/types";

// 열어본 아이템(#266). 내가 100P로 연 추천 아이템을 최근 연 순으로 보여 준다(GET /api/items/unlocked/me).
// 이미 연 아이템이라 다시 결제하지 않고 이름·판매처·가격·상품 링크를 보여 주고, 질문 글로 갈 수 있다.
// 아이템이나 질문 글이 숨겨졌으면(available = false) 내용 없이 "볼 수 없는 아이템"으로 남는다.
// 마이페이지 첫 화면(size만큼, 더 보기 없음)과 열어본 아이템 화면(/mypage/unlocked, 10개씩 더 보기)이 함께 쓴다.

const PAGE_SIZE = 10;

/** 백엔드 ItemUnlockedResponse */
type UnlockedItem = {
  unlockId: number;
  unlockedAt: string;
  paidPoints: number;
  available: boolean;
  itemId: number | null;
  title: string | null;
  seller: string | null;
  price: number | null;
  imageUrl: string | null;
  linkUrl: string | null;
  questionId: number | null;
  questionTitle: string | null;
};

/** 사용자가 넣은 주소라 http·https만 링크로 건다 */
function isWebUrl(url: string | null): url is string {
  return url !== null && /^https?:\/\//i.test(url);
}

/** size를 주면 그 수만큼만 보이고 더 보기를 두지 않는다(마이페이지 첫 화면) */
export default function UnlockedItems({ size }: { size?: number } = {}) {
  const pageSize = size ?? PAGE_SIZE;
  const [items, setItems] = useState<UnlockedItem[] | null>(null);
  const [page, setPage] = useState(0);
  const [hasNext, setHasNext] = useState(false);
  const [failed, setFailed] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<PageResponse<UnlockedItem>>(`/api/items/unlocked/me?page=0&size=${pageSize}`).then(
      (loaded) => {
        if (!active) return;
        setItems(loaded.content);
        setHasNext(size === undefined && loaded.hasNext);
      },
      () => {
        if (active) setFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, [pageSize, size]);

  /** 더 보기로 붙인 첫 줄. 붙인 뒤 여기로 초점을 옮겨, 마지막 페이지라 버튼이 사라져도 키보드로 이어서 읽게 한다 */
  const focusAfterLoad = useRef<number | null>(null);
  const listRef = useRef<HTMLUListElement>(null);

  useEffect(() => {
    const id = focusAfterLoad.current;
    if (id === null) return;
    focusAfterLoad.current = null;
    listRef.current?.querySelector<HTMLLIElement>(`[data-id="${id}"]`)?.focus();
  }, [items]);

  async function loadMore() {
    // 버튼을 disabled로 끄면 키보드 초점이 페이지 처음으로 빠져서, aria-disabled로 알리고 여기서 막는다
    if (loadingMore) return;
    setLoadingMore(true);
    setFailed(false);
    try {
      const next = await apiFetch<PageResponse<UnlockedItem>>(
        `/api/items/unlocked/me?page=${page + 1}&size=${PAGE_SIZE}`,
      );
      // 페이지 번호 방식이라, 그사이 다른 탭에서 아이템을 열면 이미 보이는 줄이 다음 페이지에 다시 온다. 붙이기 전에 거른다
      const shown = new Set((items ?? []).map((row) => row.unlockId));
      const added = next.content.filter((row) => !shown.has(row.unlockId));
      focusAfterLoad.current = added[0]?.unlockId ?? null;
      setItems((current) => [...(current ?? []), ...added]);
      setPage(next.page);
      setHasNext(next.hasNext);
    } catch {
      setFailed(true);
    } finally {
      setLoadingMore(false);
    }
  }

  if (failed && items === null) {
    return <p className={`card ${styles.state}`}>열어본 아이템을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (items === null) {
    return (
      <p className={`card ${styles.state}`} aria-busy="true">
        불러오는 중...
      </p>
    );
  }
  if (items.length === 0) {
    return (
      <div className={`card ${styles.state}`}>
        <p>아직 열어본 아이템이 없어요. 질문 글의 추천 아이템을 100P로 열면 여기에 모여요.</p>
        <Link href="/item" className="section-more">
          트렌드 아이템 보러 가기 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </div>
    );
  }
  return (
    <>
      <ul ref={listRef} className={`card list-divided ${styles.list}`}>
        {items.map((item) => (
          <li key={item.unlockId} data-id={item.unlockId} tabIndex={-1} className={styles.row}>
            <span className={styles.thumb}>
              {item.available && isWebUrl(item.imageUrl) ? (
                // 사용자가 입력한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없다(아이템 상세와 같다)
                // eslint-disable-next-line @next/next/no-img-element
                <img src={item.imageUrl} alt="" />
              ) : (
                <Icon name={item.available ? "item" : "lock"} size={22} />
              )}
            </span>
            <span className={styles.text}>
              {item.available ? (
                <>
                  <span className={styles.titleRow}>
                    <b className={`truncate ${styles.name}`}>{item.title}</b>
                    <span className={`num ${styles.meta}`}>{formatDate(item.unlockedAt)} 열람</span>
                  </span>
                  {(item.seller || item.price !== null) && (
                    <span className={`truncate ${styles.sub}`}>
                      {[item.seller, item.price !== null ? formatPrice(item.price) : null].filter(Boolean).join(" · ")}
                    </span>
                  )}
                  {/* 어느 질문의 추천인지. 모바일에서도 보이게 글로 둔다 */}
                  {item.questionTitle && (
                    <span className={`truncate ${styles.question}`}>질문: {item.questionTitle}</span>
                  )}
                </>
              ) : (
                <>
                  <span className={styles.titleRow}>
                    <b className={`truncate ${styles.name}`}>볼 수 없는 아이템이에요</b>
                    <span className={`num ${styles.meta}`}>{formatDate(item.unlockedAt)} 열람</span>
                  </span>
                  <span className={styles.sub}>아이템이나 질문 글이 숨겨져서 내용을 보여 드릴 수 없어요.</span>
                </>
              )}
            </span>
            {item.available && (
              <span className={styles.actions}>
                <Link
                  href={`/item/${item.questionId}#recommendation-${item.itemId}`}
                  className="btn btn-secondary btn-sm"
                >
                  질문 보러가기
                </Link>
                {isWebUrl(item.linkUrl) && (
                  <a href={item.linkUrl} target="_blank" rel="noopener noreferrer" className="btn btn-primary btn-sm">
                    상품 보러가기
                  </a>
                )}
              </span>
            )}
          </li>
        ))}
      </ul>
      {/* 오류 안내는 role="alert"(STYLEGUIDE.md) */}
      {failed && (
        <p role="alert" className={`card ${styles.state}`}>
          더 불러오지 못했어요. 잠시 후 다시 시도해 주세요.
        </p>
      )}
      {hasNext && (
        <button
          type="button"
          className={`btn btn-secondary ${styles.more}`}
          onClick={loadMore}
          aria-disabled={loadingMore || undefined}
        >
          {loadingMore ? "불러오는 중..." : "더 보기"}
        </button>
      )}
    </>
  );
}
