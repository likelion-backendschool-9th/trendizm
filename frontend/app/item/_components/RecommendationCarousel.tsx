"use client";

import Link from "next/link";
import { useState } from "react";
import type { ItemPreview } from "@/app/item/_lib/types";

type RecommendationCarouselProps = {
  questionId: number;
  questionTitle: string;
  /** 서버가 "추천해요" 많은 순으로 준 최대 5개 */
  previews: ItemPreview[];
};

// 질문 목록 오른쪽의 추천 아이템 캐러셀. 한 번에 한 장만 보이고 ‹ › 버튼으로 넘긴다.
// 목록 응답은 항상 잠긴 미리보기라 아이템 정보 대신 추천한 사람의 연령대·성별과 추천 수만 보여 주고,
// 카드를 누르면 상세에서 그 추천 아이템 카드(#recommendation-{id})로 바로 간다.
export default function RecommendationCarousel({
  questionId,
  questionTitle,
  previews,
}: RecommendationCarouselProps) {
  const [index, setIndex] = useState(0);
  const current = previews[Math.min(index, previews.length - 1)];
  const total = previews.length;

  return (
    <section
      aria-label={`${questionTitle} 추천 아이템 ${total}개`}
      aria-roledescription="carousel"
      style={{
        display: "flex",
        flexDirection: "column",
        gap: 6,
        flexShrink: 0,
        width: 184,
      }}
    >
      <Link
        href={`/item/${questionId}#recommendation-${current.id}`}
        aria-label={`추천 ${index + 1}번째 아이템 보기 (추천해요 ${current.likeCount})`}
        style={{
          display: "flex",
          flexDirection: "column",
          gap: 6,
          padding: 10,
          border: "1px solid #999",
          background: "#fff",
        }}
      >
        <span
          aria-hidden
          style={{
            position: "relative",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            height: 56,
            background: "#eee",
            fontSize: 20,
          }}
        >
          <span
            style={{
              position: "absolute",
              top: 4,
              left: 4,
              padding: "1px 6px",
              background: "#111",
              color: "#fff",
              fontSize: 10,
              fontWeight: 700,
            }}
          >
            {index + 1}
          </span>
          🔒
        </span>
        <span style={{ display: "flex", flexWrap: "wrap", gap: 4, fontSize: 10 }}>
          {[current.targetAgeGroup, current.targetGender].filter(Boolean).length === 0 ? (
            <span style={{ color: "#777" }}>추천한 사람 정보 없음</span>
          ) : (
            [current.targetAgeGroup, current.targetGender].filter(Boolean).map((label) => (
              <span key={label} style={{ padding: "1px 6px", border: "1px solid #999", borderRadius: 999 }}>
                {label}
              </span>
            ))
          )}
        </span>
        <span style={{ fontSize: 11, fontWeight: 700 }}>👍 추천해요 {current.likeCount}</span>
      </Link>

      {total > 1 && (
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", fontSize: 11 }}>
          <button
            type="button"
            onClick={() => setIndex((value) => Math.max(0, value - 1))}
            disabled={index === 0}
            aria-label="이전 추천 아이템"
            style={{
              width: 28,
              height: 28,
              border: "1px solid #999",
              background: "#fff",
              cursor: index === 0 ? "default" : "pointer",
              opacity: index === 0 ? 0.4 : 1,
            }}
          >
            ‹
          </button>
          <span aria-live="polite">
            {index + 1} / {total}
          </span>
          <button
            type="button"
            onClick={() => setIndex((value) => Math.min(total - 1, value + 1))}
            disabled={index === total - 1}
            aria-label="다음 추천 아이템"
            style={{
              width: 28,
              height: 28,
              border: "1px solid #999",
              background: "#fff",
              cursor: index === total - 1 ? "default" : "pointer",
              opacity: index === total - 1 ? 0.4 : 1,
            }}
          >
            ›
          </button>
        </div>
      )}
    </section>
  );
}
