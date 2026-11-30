"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import RecommendForm from "@/app/item/[id]/_components/RecommendForm";
import { formatPrice } from "@/app/item/_lib/format";
import type { ItemRecommendation } from "@/app/item/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type RecommendationsProps = {
  questionId: number;
  recommendations: ItemRecommendation[];
};

// 추천 아이템 목록 (서버가 "추천해요" 많은 순으로 준다). 잠긴 카드는 열기 버튼(100P)만 보이고, 열면 서버에서 다시 받아 열린 카드로 바뀐다.
// "추천해요"는 열어 본 아이템에만 누를 수 있고, 내 추천에는 수만 보인다.
// 누르면 그 자리에서 버튼·수만 바꾸고 순서는 그대로 둔다(다시 받아 정렬하면 누른 카드가 움직여서). 새 순서는 다음에 열 때 반영된다.
// 카드마다 id(recommendation-{id})를 달아 목록 캐러셀에서 누른 카드로 바로 이동할 수 있게 한다.
// 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다.
export default function Recommendations({
  questionId,
  recommendations,
}: RecommendationsProps) {
  const router = useRouter();
  const [unlockingId, setUnlockingId] = useState<number | null>(null);
  /** "추천해요" 요청 중인 카드들. 여러 카드를 연달아 눌러도 각각 응답이 올 때까지 막는다 */
  const [likingIds, setLikingIds] = useState<ReadonlySet<number>>(() => new Set());
  /** 이 화면에서 누른 "추천해요" 결과. 서버에서 다시 받지 않고 이 값으로 버튼·수를 보여 준다 */
  const [likeOverrides, setLikeOverrides] = useState<Record<number, Pick<ItemRecommendation, "likeCount" | "likedByMe">>>({});
  const shown = recommendations.map((item) => ({ ...item, ...likeOverrides[item.id] }));
  const [message, setMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);

  async function unlock(item: ItemRecommendation) {
    if (!window.confirm(`${item.unlockPrice}P를 써서 이 추천 아이템을 열까요?`)) {
      return;
    }
    setUnlockingId(item.id);
    setMessage(null);
    try {
      await apiFetch(`/api/items/recommendations/${item.id}/unlock`, { method: "POST" });
      router.refresh();
    } catch (error) {
      if (error instanceof ApiError && error.code === "INSUFFICIENT_POINT_BALANCE") {
        setMessage("포인트가 부족해요. 호불호 평점에 후기를 처음 쓰면 10P를 받을 수 있어요.");
      } else if (error instanceof ApiError && error.status !== 401) {
        setMessage(error.message);
      }
    } finally {
      setUnlockingId(null);
    }
  }

  /** "추천해요"·취소. 화면을 먼저 바꾸고, 실패하면 되돌린다. 순서는 바꾸지 않는다 */
  async function toggleLike(item: ItemRecommendation) {
    const before = { likeCount: item.likeCount, likedByMe: item.likedByMe };
    const after = {
      likeCount: item.likeCount + (item.likedByMe ? -1 : 1),
      likedByMe: !item.likedByMe,
    };
    setLikingIds((current) => new Set(current).add(item.id));
    setMessage(null);
    setLikeOverrides((current) => ({ ...current, [item.id]: after }));
    try {
      await apiFetch(`/api/items/recommendations/${item.id}/likes`, {
        method: item.likedByMe ? "DELETE" : "POST",
      });
    } catch (error) {
      setLikeOverrides((current) => ({ ...current, [item.id]: before }));
      if (error instanceof ApiError && error.status !== 401) {
        setMessage(error.message);
      }
    } finally {
      setLikingIds((current) => {
        const next = new Set(current);
        next.delete(item.id);
        return next;
      });
    }
  }

  return (
    <section id="recommendations">
      <div
        style={{
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          marginBottom: 20,
        }}
      >
        <div>
          <h2 style={{ fontSize: 20, fontWeight: 700 }}>
            추천 아이템 {recommendations.length}
          </h2>
          <p style={{ marginTop: 4, fontSize: 12, color: "#777" }}>
            잠긴 아이템은 100P로 열 수 있고, 낸 포인트는 추천한 사람에게 가요. 추천 많은 순이에요
          </p>
        </div>
        <button
          type="button"
          onClick={() => setFormOpen((open) => !open)}
          aria-expanded={formOpen}
          style={{
            padding: "10px 16px",
            border: "1px solid #111",
            background: formOpen ? "#111" : "#fff",
            color: formOpen ? "#fff" : "#111",
            fontSize: 13,
            fontWeight: 700,
            cursor: "pointer",
          }}
        >
          {formOpen ? "추천 닫기" : "+ 아이템 추천하기"}
        </button>
      </div>

      {formOpen && (
        <RecommendForm
          questionId={questionId}
          onDone={() => {
            setFormOpen(false);
            router.refresh();
          }}
        />
      )}

      {message && (
        <p
          role="alert"
          style={{
            marginBottom: 16,
            padding: "12px 16px",
            border: "1px solid #c00",
            color: "#c00",
            fontSize: 13,
          }}
        >
          {message}
        </p>
      )}

      {recommendations.length === 0 ? (
        <p
          style={{
            padding: "40px 0",
            border: "1px solid #ddd",
            textAlign: "center",
            fontSize: 14,
            color: "#777",
          }}
        >
          아직 추천이 없어요. 아는 아이템이 있다면 추천해 주세요.
        </p>
      ) : (
        <ul
          style={{
            display: "flex",
            flexDirection: "column",
            gap: 16,
            listStyle: "none",
          }}
        >
          {shown.map((item) => (
            <li
              key={item.id}
              id={`recommendation-${item.id}`}
              style={{
                // 목록 캐러셀에서 이 카드로 이동했을 때 화면 맨 위에 딱 붙지 않게 조금 띄운다
                scrollMarginTop: 24,
                display: "flex",
                flexWrap: "wrap",
                gap: 28,
                padding: 20,
                border: "1px solid #111",
              }}
            >
              {item.locked ? (
                <LockedCard
                  item={item}
                  unlocking={unlockingId === item.id}
                  onUnlock={() => unlock(item)}
                />
              ) : (
                <OpenCard
                  item={item}
                  liking={likingIds.has(item.id)}
                  onToggleLike={() => toggleLike(item)}
                />
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function LockedCard({
  item,
  unlocking,
  onUnlock,
}: {
  item: ItemRecommendation;
  unlocking: boolean;
  onUnlock: () => void;
}) {
  return (
    <>
      <div
        aria-hidden
        style={{
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
          width: 160,
          height: 160,
          background: "#eee",
          border: "1px solid #ddd",
          fontSize: 32,
          filter: "blur(0.5px)",
        }}
      >
        🔒
      </div>
      <div
        style={{
          display: "flex",
          flexDirection: "column",
          justifyContent: "center",
          gap: 12,
          flex: "1 1 240px",
        }}
      >
        <p style={{ fontSize: 13, color: "#777" }}>
          {item.authorNickname}님의 추천 · 👍 추천해요 {item.likeCount}
        </p>
        <p style={{ fontSize: 16, fontWeight: 700 }}>
          이름·가격·판매처가 가려져 있어요
        </p>
        <p style={{ fontSize: 12, color: "#777" }}>열어 보면 이 아이템을 추천할 수 있어요</p>
        <button
          type="button"
          onClick={onUnlock}
          disabled={unlocking}
          style={{
            alignSelf: "flex-start",
            padding: "12px 20px",
            border: "none",
            background: "#111",
            color: "#fff",
            fontSize: 14,
            fontWeight: 700,
            cursor: unlocking ? "wait" : "pointer",
            opacity: unlocking ? 0.6 : 1,
          }}
        >
          {unlocking ? "여는 중..." : `🔓 ${item.unlockPrice}P로 열기`}
        </button>
      </div>
    </>
  );
}

function OpenCard({
  item,
  liking,
  onToggleLike,
}: {
  item: ItemRecommendation;
  liking: boolean;
  onToggleLike: () => void;
}) {
  return (
    <>
      {item.imageUrl ? (
        // 사용자가 입력한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없다
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={item.imageUrl}
          alt={item.title ?? "추천 아이템"}
          width={160}
          height={160}
          style={{
            display: "block",
            width: 160,
            height: 160,
            objectFit: "cover",
            border: "1px solid #ddd",
          }}
        />
      ) : (
        <div
          aria-hidden
          style={{
            width: 160,
            height: 160,
            background: "#f3f3f3",
            border: "1px solid #ddd",
          }}
        />
      )}
      <div style={{ flex: "1 1 240px", minWidth: 0 }}>
        <p style={{ fontSize: 11, color: "#777" }}>
          {item.authorNickname}님의 추천
          {item.mine && " (내 추천)"}
          {item.seller && ` · ${item.seller}`}
        </p>
        <h3 style={{ marginTop: 10, fontSize: 20, fontWeight: 700 }}>
          {item.title}
        </h3>
        {item.price !== null && (
          <p style={{ marginTop: 8, fontSize: 18, fontWeight: 700 }}>
            {formatPrice(item.price)}
          </p>
        )}
        {item.tags && item.tags.length > 0 && (
          <ul
            aria-label="아이템 특징"
            style={{
              display: "flex",
              flexWrap: "wrap",
              gap: 6,
              marginTop: 12,
              listStyle: "none",
            }}
          >
            {item.tags.map((tag) => (
              <li
                key={tag}
                style={{
                  padding: "4px 8px",
                  border: "1px solid #111",
                  fontSize: 11,
                }}
              >
                {tag}
              </li>
            ))}
          </ul>
        )}
        <p
          style={{
            marginTop: 12,
            fontSize: 14,
            lineHeight: 1.7,
            whiteSpace: "pre-wrap",
          }}
        >
          {item.description}
        </p>
        <div style={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: 10, marginTop: 16 }}>
          {item.mine ? (
            <>
              <span style={{ fontSize: 13, color: "#555" }}>👍 추천해요 {item.likeCount}</span>
              <span style={{ fontSize: 12, color: "#777" }}>내 추천은 추천할 수 없어요</span>
            </>
          ) : (
            <button
              type="button"
              onClick={onToggleLike}
              disabled={liking}
              aria-pressed={item.likedByMe}
              style={{
                padding: "10px 16px",
                border: "1px solid #111",
                background: item.likedByMe ? "#111" : "#fff",
                color: item.likedByMe ? "#fff" : "#111",
                fontSize: 13,
                fontWeight: 700,
                cursor: liking ? "wait" : "pointer",
                opacity: liking ? 0.6 : 1,
              }}
            >
              👍 추천해요 {item.likeCount}
            </button>
          )}
        </div>
        {item.linkUrl && (
          <a
            href={item.linkUrl}
            target="_blank"
            rel="noopener noreferrer"
            style={{
              display: "inline-block",
              marginTop: 16,
              padding: "12px 20px",
              background: "#111",
              color: "#fff",
              fontSize: 14,
              fontWeight: 700,
            }}
          >
            상품 보러가기 →
          </a>
        )}
      </div>
    </>
  );
}
