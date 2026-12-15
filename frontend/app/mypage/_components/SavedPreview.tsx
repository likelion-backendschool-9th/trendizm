"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import SavedContentCard, { type SavedContent } from "@/app/mypage/_components/SavedContentCard";
import styles from "@/app/mypage/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import type { PageResponse } from "@/lib/api/types";

// 마이페이지 첫 화면의 "저장한 콘텐츠"(#229). 최근 저장한 몇 개만 보여 주고, 전체는 /mypage/saved에서 본다.
// GET /api/saves/me?size=를 부른다. 숨겨지거나 지워진 글도 "볼 수 없는 글"로 함께 보인다(저장한 콘텐츠 화면과 같다).

export default function SavedPreview({ size }: { size: number }) {
  const [saves, setSaves] = useState<SavedContent[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<PageResponse<SavedContent>>(`/api/saves/me?page=0&size=${size}`).then(
      (loaded) => {
        if (active) setSaves(loaded.content);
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
    return <p className={`card ${styles.savedState}`}>저장한 콘텐츠를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (saves === null) {
    return <p className={`card ${styles.savedState}`} aria-busy="true">불러오는 중...</p>;
  }
  if (saves.length === 0) {
    return (
      <div className={`card ${styles.savedState}`}>
        <p>
          아직 저장한 콘텐츠가 없어요. 글에서 <Icon name="bookmark" size={14} strokeWidth={2} /> 저장을 누르면 여기에 모여요.
        </p>
        <Link href="/item" className="section-more">
          트렌드 아이템 보러 가기 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </div>
    );
  }
  return (
    <div className={`card list-divided ${styles.savedList}`}>
      {saves.map((content) => (
        <SavedContentCard key={content.id} content={content} />
      ))}
    </div>
  );
}
