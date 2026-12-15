"use client";

import Link from "next/link";
import { useState } from "react";
import AdDisclosureTags from "@/app/item/_components/AdDisclosureTags";
import styles from "@/app/item/_components/ItemList.module.css";
import type { ItemPreview } from "@/app/item/_lib/types";
import Icon from "@/components/Icon";

type RecommendationCarouselProps = {
  questionId: number;
  questionTitle: string;
  /** 서버가 "추천해요" 많은 순으로 준 최대 5개 */
  previews: ItemPreview[];
};

// 질문 목록 오른쪽의 추천 아이템 캐러셀. 한 번에 한 장만 보이고 ‹ › 버튼으로 넘긴다.
// 목록 응답은 항상 잠긴 미리보기라 아이템 정보 대신 추천한 사람의 연령대·성별, 광고 표시, 추천 수만 보여 주고,
// 카드를 누르면 상세에서 그 추천 아이템 카드(#recommendation-{id})로 바로 간다.
// 모양은 잠긴 미리보기(점선 상자 + 자물쇠)이고, 배치는 ItemList.module.css에 있다.
export default function RecommendationCarousel({
  questionId,
  questionTitle,
  previews,
}: RecommendationCarouselProps) {
  const [index, setIndex] = useState(0);
  const current = previews[Math.min(index, previews.length - 1)];
  const total = previews.length;
  const targets = [current.targetAgeGroup, current.targetGender].filter(Boolean);

  return (
    <section
      aria-label={`${questionTitle} 추천 아이템 ${total}개`}
      aria-roledescription="carousel"
      className={styles.side}
    >
      <Link
        href={`/item/${questionId}#recommendation-${current.id}`}
        aria-label={`추천 ${index + 1}번째 아이템 보기 (추천해요 ${current.likeCount})`}
        className={styles.lockb}
      >
        <Icon name="lock" size={18} />
        <span className={styles.lockTags}>
          <AdDisclosureTags values={current.adDisclosures} compact />
          {targets.length === 0 ? (
            <span className="b-mut b-fw-normal">추천한 사람 정보 없음</span>
          ) : (
            targets.map((label) => (
              <span key={label} className="b-tag">
                {label}
              </span>
            ))
          )}
        </span>
        <span className={styles.lockLike}>
          <Icon name="thumb-up" size={14} strokeWidth={2} />
          추천해요 <span className="num">{current.likeCount}</span>
        </span>
      </Link>

      {total > 1 ? (
        <div className={styles.sideRow}>
          <button
            type="button"
            onClick={() => setIndex((value) => Math.max(0, value - 1))}
            disabled={index === 0}
            aria-label="이전 추천 아이템"
            className="b-btn b-btn-sec b-btn-sm"
          >
            <Icon name="chevron-left" size={14} strokeWidth={2} />
          </button>
          <span aria-live="polite" className="num">
            {index + 1} / {total}
          </span>
          <button
            type="button"
            onClick={() => setIndex((value) => Math.min(total - 1, value + 1))}
            disabled={index === total - 1}
            aria-label="다음 추천 아이템"
            className="b-btn b-btn-sec b-btn-sm"
          >
            <Icon name="chevron-right" size={14} strokeWidth={2} />
          </button>
        </div>
      ) : (
        <div className={styles.sideRow}>
          <span>추천 아이템 {total}개</span>
          <span>잠금</span>
        </div>
      )}
    </section>
  );
}
