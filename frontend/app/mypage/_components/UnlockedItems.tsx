"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "@/app/mypage/_components/UnlockedItems.module.css";
import { formatDate, formatPrice } from "@/app/item/_lib/format";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import type { PageResponse } from "@/lib/api/types";

// 열어본 아이템(#266). 내가 100P로 연 추천 아이템을 최근 연 순으로 보여 준다(GET /api/items/unlocked/me).
// 이미 연 아이템이라 다시 결제하지 않고 이름·판매처·가격·상품 링크를 보여 주고, 질문 글로 갈 수 있다.
// 아이템이나 질문 글이 숨겨졌으면(available = false) 내용 없이 "볼 수 없는 아이템"으로 남는다.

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

export default function UnlockedItems() {
  const [items, setItems] = useState<UnlockedItem[] | null>(null);
  const [page, setPage] = useState(0);
  const [hasNext, setHasNext] = useState(false);
  const [failed, setFailed] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<PageResponse<UnlockedItem>>(`/api/items/unlocked/me?page=0&size=${PAGE_SIZE}`).then(
      (loaded) => {
        if (!active) return;
        setItems(loaded.content);
        setHasNext(loaded.hasNext);
      },
      () => {
        if (active) setFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, []);

  async function loadMore() {
    setLoadingMore(true);
    try {
      const next = await apiFetch<PageResponse<UnlockedItem>>(
        `/api/items/unlocked/me?page=${page + 1}&size=${PAGE_SIZE}`,
      );
      setItems((current) => [...(current ?? []), ...next.content]);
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
      <ul className={`card list-divided ${styles.list}`}>
        {items.map((item) => (
          <li key={item.unlockId} className={styles.row}>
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
                  title={item.questionTitle ?? undefined}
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
      {failed && <p className={`card ${styles.state}`}>더 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      {hasNext && (
        <button type="button" className={`btn btn-secondary ${styles.more}`} onClick={loadMore} disabled={loadingMore}>
          {loadingMore ? "불러오는 중..." : "더 보기"}
        </button>
      )}
    </>
  );
}
