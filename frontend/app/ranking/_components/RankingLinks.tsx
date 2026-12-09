"use client";

import { useState } from "react";
import styles from "@/app/ranking/_components/RankingLinks.module.css";
import type { RankingLink } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";

/** 한 번에 보여 줄 링크 수. 더보기·뒤로가기를 누르면 이만큼씩 넘긴다 */
const PAGE_SIZE = 3;

type RankingLinksProps = {
  links: RankingLink[];
};

// 순위 키워드의 관련 링크. API는 링크를 전부 주고, 화면은 3개씩 보여 준다.
// 제목 줄 오른쪽의 더보기는 다음 3개, 뒤로가기는 앞의 3개로 바꾼다(아래에 이어 붙이지 않는다).
// 넘길 쪽이 없는 버튼은 숨기되 자리는 남겨, 넘길 때 버튼 위치가 바뀌지 않게 한다. 링크가 3개 이하면 버튼 자리도 없다.
// 버튼을 링크 칸 옆이 아니라 제목 줄에 두어서, 넘겨도 링크 칸 너비는 바뀌지 않는다.
// 썸네일이 없거나(플랫폼 정책상 표시할 수 없는 경우 등) 불러오지 못하면 회색 면에 그림 아이콘을 보여 준다.
export default function RankingLinks({ links }: RankingLinksProps) {
  const [page, setPage] = useState(0);
  const pageCount = Math.ceil(links.length / PAGE_SIZE);
  const start = page * PAGE_SIZE;

  return (
    <>
      <div className={styles.head}>
        <h3 className={styles.title}>관련 링크</h3>
        {pageCount > 1 && (
          <div className={styles.pager}>
            <PageButton
              label="뒤로가기"
              arrow="chevron-left"
              invisible={page === 0}
              onClick={() => setPage(page - 1)}
            />
            {/* 더보기가 아래에 이어 붙이지 않고 묶음을 바꾸므로, 몇 번째 묶음인지 알려 준다. */}
            <span className={`num ${styles.pageNumber}`}>
              <span className="sr-only">관련 링크 묶음 </span>
              {page + 1} / {pageCount}
            </span>
            <PageButton
              label="더보기"
              arrow="chevron-right"
              invisible={page === pageCount - 1}
              onClick={() => setPage(page + 1)}
            />
          </div>
        )}
      </div>
      <ul className={styles.list}>
        {links.slice(start, start + PAGE_SIZE).map((link) => (
          <li key={link.id}>
            <a href={link.url} target="_blank" rel="noopener noreferrer" className={styles.link}>
              <RankingThumbnail src={link.thumbnailUrl} />
              <span className={styles.body}>
                {/* 제목은 게시물 캡션 전체라 길고 줄바꿈이 섞여 있어 두 줄까지만 보여 준다. */}
                <span className={`clamp-2 ${styles.linkTitle}`}>{link.title ?? "제목 없음"}</span>
                {link.publishedAt && (
                  <time dateTime={link.publishedAt} className={`num ${styles.date}`}>
                    {formatDate(link.publishedAt)}
                  </time>
                )}
                {link.description && (
                  // 설명은 두 줄까지만 보여 주고, 넘치면 둘째 줄 끝에 말줄임표(…)를 붙여 자른다.
                  // 띄어쓰기 없는 긴 글자(주소 등)도 칸 안에서 줄을 바꿔 두 줄 안에 들어오게 한다(base.css의 overflow-wrap).
                  <span className={`clamp-2 ${styles.description}`}>{link.description}</span>
                )}
              </span>
            </a>
          </li>
        ))}
      </ul>
    </>
  );
}

// 관련 링크 썸네일. 백엔드가 받아 저장한 파일(/images/thumbs/...)이고, 예전 데이터에는 플랫폼 CDN 주소가 섞여 있어
// next/image 대신 <img>를 쓴다.
// 썸네일 주소가 없거나(null), 만료되거나 지워져 불러오지 못하면 깨진 그림 대신 회색 면(.thumb)에 그림 아이콘을 보여 준다.
// 제목이 바로 옆에 있어 alt는 비운다.
function RankingThumbnail({ src }: { src: string | null }) {
  const [failed, setFailed] = useState(false);

  return (
    <span className="thumb ratio-16x9">
      {failed || !src ? (
        <Icon name="image" size={28} className={styles.thumbIcon} />
      ) : (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          // 서버에서 그린 이미지가 화면 준비(하이드레이션) 전에 실패하면 onError가 불리지 않으므로,
          // 붙을 때 이미 실패한 이미지(불러오기는 끝났는데 크기가 0)인지 한 번 더 본다.
          ref={(img) => {
            if (img?.complete && img.naturalWidth === 0) {
              setFailed(true);
            }
          }}
          src={src}
          alt=""
          loading="lazy"
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
        />
      )}
    </span>
  );
}

type PageButtonProps = {
  label: string;
  /** 화살표 아이콘. 왼쪽 화살표는 글자 앞에, 오른쪽 화살표는 글자 뒤에 놓는다 */
  arrow: "chevron-left" | "chevron-right";
  /** 넘길 쪽이 없으면 숨긴다. 자리는 남고, 화면·키보드·스크린리더에서는 빠진다(visibility: hidden) */
  invisible: boolean;
  onClick: () => void;
};

function PageButton({ label, arrow, invisible, onClick }: PageButtonProps) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`btn btn-soft btn-sm btn-pill ${styles.pageButton}`}
      data-invisible={invisible ? "" : undefined}
    >
      {arrow === "chevron-left" && <Icon name={arrow} size={14} strokeWidth={2} />}
      {label}
      {arrow === "chevron-right" && <Icon name={arrow} size={14} strokeWidth={2} />}
    </button>
  );
}

/** 2026-11-20T18:00:00 → 2026.11.20. 시간대 없는 날짜라 Date로 바꾸지 않고 그대로 자른다 */
function formatDate(value: string): string {
  return value.slice(0, 10).replaceAll("-", ".");
}
