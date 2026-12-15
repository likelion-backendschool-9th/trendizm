"use client";

import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "@/app/mypage/_components/UnlockedItems.module.css";
import { formatDate, formatPrice } from "@/app/item/_lib/format";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import Pagination from "@/components/Pagination";
import { ApiError, toApiPage, type PageResponse } from "@/lib/api/types";

// 열어본 아이템(#266). 내가 100P로 연 추천 아이템을 최근 연 순으로 보여 준다(GET /api/items/unlocked/me).
// 이미 연 아이템이라 다시 결제하지 않고 이름·판매처·가격·상품 링크를 보여 주고, 질문 글로 갈 수 있다.
// 아이템이나 질문 글이 숨겨졌으면(available = false) 내용 없이 "볼 수 없는 아이템"으로 남는다.
// 마이페이지 첫 화면(UnlockedItems, 몇 개만)과 열어본 아이템 화면(UnlockedItemsPaged, 10개씩 페이지 번호)이 함께 쓴다.

const PAGE_SIZE = 10;

/** 백엔드 ItemsUnlockedMeResponse */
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

const LOAD_ERROR = "열어본 아이템을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.";

/** 마이페이지 첫 화면: 최근 size개만 보인다. 더 보려면 "전체 보기"(/mypage/unlocked) */
export default function UnlockedItems({ size }: { size: number }) {
  const [items, setItems] = useState<UnlockedItem[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<PageResponse<UnlockedItem>>(`/api/items/unlocked/me?page=0&size=${size}`).then(
      (loaded) => active && setItems(loaded.content),
      () => active && setFailed(true),
    );
    return () => {
      active = false;
    };
  }, [size]);

  if (failed) return <LoadError />;
  return <UnlockedList items={items} />;
}

/**
 * 열어본 아이템 화면: 주소의 ?page=를 읽어 10개씩 보이고 아래에 페이지 번호를 둔다(저장한 콘텐츠와 같은 방식).
 * useSearchParams를 써서 화면에서 Suspense로 감싼다.
 */
export function UnlockedItemsPaged() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const page = toApiPage(searchParams.get("page"));
  const [loaded, setLoaded] = useState<{ page: number; data: PageResponse<UnlockedItem> } | null>(null);
  const [failed, setFailed] = useState(false);
  /** 받은 목록이 지금 페이지 것이 아니면(바꾸는 중이면) 이전 목록 대신 "불러오는 중"을 보인다 */
  const data = loaded?.page === page ? loaded.data : null;

  useEffect(() => {
    let active = true;
    apiFetch<PageResponse<UnlockedItem>>(`/api/items/unlocked/me?page=${page}&size=${PAGE_SIZE}`)
      .then((response) => {
        if (!active) return;
        // 없는 페이지로 들어왔으면 마지막 페이지로 옮긴다
        if (response.content.length === 0 && page > 0) {
          router.replace(response.totalPages > 1 ? `${pathname}?page=${response.totalPages}` : pathname, { scroll: false });
          return;
        }
        setLoaded({ page, data: response });
        setFailed(false);
      })
      .catch((error) => {
        // 401이면 apiFetch가 로그인 화면으로 보낸다
        if (active && !(error instanceof ApiError && error.status === 401)) setFailed(true);
      });
    return () => {
      active = false;
    };
  }, [page, pathname, router]);

  if (failed) return <LoadError />;
  return (
    <>
      <UnlockedList items={data?.content ?? null} />
      {data && <Pagination currentPage={data.page + 1} totalPages={data.totalPages} />}
    </>
  );
}

/** 오류 안내는 role="alert"(STYLEGUIDE.md) */
function LoadError() {
  return (
    <p role="alert" className={`card ${styles.state}`}>
      {LOAD_ERROR}
    </p>
  );
}

function UnlockedList({ items }: { items: UnlockedItem[] | null }) {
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
  );
}
