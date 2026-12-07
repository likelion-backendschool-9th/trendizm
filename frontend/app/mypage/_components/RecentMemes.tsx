"use client";

import Image from "next/image";
import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "@/app/mypage/_components/RecentMemes.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { lookupHref, thumbnailSrc } from "@/lib/lookupLinks";

// 최근 본 밈(#194). 로그인 회원이 본 밈 문서를 최신순으로 보여 준다(GET /api/activity/me/recent-memes, size 1~20).
// 같은 문서는 한 번만, 숨기거나 지운 문서는 빠진다. 기록은 90일 보관한다.
// 마이페이지 첫 화면(몇 개만)과 최근 본 밈 화면(/mypage/recent)이 함께 쓴다.
// 경고 문서(warned)는 썸네일을 흐리게 하고 "주의"를 붙인다. 누르면 밈 검색 화면이 경고 안내를 거친다(WarningGate).

/** 백엔드 MemeCardResponse */
type RecentMeme = {
  id: number;
  word: string;
  title: string | null;
  thumbnail: string | null;
  warned: boolean;
};

export default function RecentMemes({ size }: { size: number }) {
  const [memes, setMemes] = useState<RecentMeme[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<RecentMeme[]>(`/api/activity/me/recent-memes?size=${size}`).then(
      (loaded) => {
        if (active) setMemes(loaded);
      },
      () => {
        if (active) setFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, [size]);

  if (failed) {
    return <p className={`card ${styles.state}`}>최근 본 밈을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (memes === null) {
    // 불러오는 동안 목록과 같은 높이의 자리를 둔다. 응답이 왔을 때 아래 구역(계정 설정 등)이 밀리지 않게
    return (
      <ul className={`card list-divided ${styles.list}`} aria-busy="true" aria-label="최근 본 밈을 불러오는 중">
        {Array.from({ length: Math.min(size, 3) }, (_, index) => (
          <li key={index} className={styles.row} aria-hidden="true">
            <span className={`thumb ratio-16x9 skeleton ${styles.thumb}`} />
          </li>
        ))}
      </ul>
    );
  }
  if (memes.length === 0) {
    return (
      <div className={`card ${styles.state}`}>
        <p>아직 본 밈이 없어요. 궁금한 밈을 검색해 보세요.</p>
        <Link href="/lookup" className="section-more">
          밈 검색으로 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </div>
    );
  }
  return (
    <ul className={`card list-divided ${styles.list}`}>
      {memes.map((meme) => (
        <li key={meme.id}>
          <Link href={lookupHref(meme.word, { meme: meme.id })} className={styles.row}>
            <span className={`thumb ratio-16x9 ${styles.thumb}`}>
              {meme.thumbnail ? (
                // 사용자 출처에서 받아 둔 썸네일이라 크기 최적화 없이 그대로 쓴다(밈 검색 화면과 같다)
                <Image
                  src={thumbnailSrc(meme.thumbnail)}
                  alt=""
                  fill
                  unoptimized
                  className={meme.warned ? styles.blurred : undefined}
                />
              ) : (
                <Icon name="image" size={20} />
              )}
            </span>
            <span className={styles.text}>
              <span className={styles.wordRow}>
                <b className={`truncate ${styles.word}`}>{meme.word}</b>
                {meme.warned && <span className="badge badge-danger">주의</span>}
              </span>
              {/* 경고 문서는 출처 제목에 문제 표현이 있을 수 있어 뺀다. 밈 검색처럼 문서를 열 때 경고 확인을 거친다 */}
              {meme.title && !meme.warned && <span className={`truncate ${styles.title}`}>{meme.title}</span>}
            </span>
            <Icon name="chevron-right" size={16} />
          </Link>
        </li>
      ))}
    </ul>
  );
}
