"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import AdDisclosureNote from "@/app/item/[id]/_components/AdDisclosureNote";
import RecommendForm from "@/app/item/[id]/_components/RecommendForm";
import styles from "@/app/item/[id]/_components/Recommendations.module.css";
import AdDisclosureTags from "@/app/item/_components/AdDisclosureTags";
import { hasAdLabel, isAdminMarked } from "@/app/item/_lib/adDisclosure";
import { formatPrice } from "@/app/item/_lib/format";
import {
  ITEM_COMMENT_TARGET_EVENT,
  ITEM_COMMENTS_REFRESH_EVENT,
  type ItemCommentTarget,
  type ItemRecommendation,
} from "@/app/item/_lib/types";
import BModal from "@/components/BModal";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import LoginPrompt from "@/components/LoginPrompt";
import BlockButton from "@/app/item/[id]/_components/BlockButton";
import ReportButton from "@/components/ReportButton";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { REVIEW_REWARD_POINT } from "@/lib/points";
import { useScrollToHash } from "@/lib/useScrollToHash";

type RecommendationsProps = {
  questionId: number;
  recommendations: ItemRecommendation[];
  /** 서버가 로그인 없이 그렸는지(renderedAsGuest). 그렇다면 [아이템 추천하기]를 눌러도 폼 대신 로그인 안내를 보인다 */
  asGuest: boolean;
};

// 추천 아이템 목록 (서버가 "추천해요" 많은 순으로 준다). 잠긴 카드는 열기 버튼(100P)만 보이고, 열면 서버에서 다시 받아 열린 카드로 바뀐다.
// "추천해요"는 열어 본 아이템에만 누를 수 있고, 내 추천에는 수만 보인다.
// 신고도 열어 본 아이템에만 있다(내용을 보고 신고하게. 서버도 열지 않은 아이템은 ITEM_ACCUSE_NOT_UNLOCKED로 막는다). 내 추천에는 없다.
// 누르면 그 자리에서 버튼·수만 바꾸고 순서는 그대로 둔다(다시 받아 정렬하면 누른 카드가 움직여서). 새 순서는 다음에 열 때 반영된다.
// 카드마다 id(recommendation-{id})를 달아 목록 캐러셀에서 누른 카드로 바로 이동할 수 있게 한다.
// 로그인하지 않았으면(asGuest) 추천 폼 대신 로그인 안내를 보인다(다 쓰고 등록할 때 로그인 화면으로 넘어가며 쓴 내용이 사라지지 않게).
// 열기·추천해요·신고·차단은 누르면 apiFetch가 로그인 화면으로 보낸다.
// 추천 아이템 카드는 한 장씩 넘기지 않고 전부 세로로 늘어놓는다. 위 이동(#recommendation-{id})으로 카드에 바로 갈 수 있어야 해서다.
export default function Recommendations({
  questionId,
  recommendations,
  asGuest,
}: RecommendationsProps) {
  // 로그인 뒤 "#recommendations"로 돌아오면 추천 아이템 칸으로 옮긴다(LoginPrompt anchor)
  useScrollToHash("recommendations");
  const router = useRouter();
  const [unlockingId, setUnlockingId] = useState<number | null>(null);
  /** 열기 전에 확인 팝업으로 묻고 있는 카드 */
  const [confirming, setConfirming] = useState<ItemRecommendation | null>(null);
  /** "추천해요" 요청 중인 카드들. 여러 카드를 연달아 눌러도 각각 응답이 올 때까지 막는다 */
  const [likingIds, setLikingIds] = useState<ReadonlySet<number>>(() => new Set());
  /** 이 화면에서 누른 "추천해요" 결과. 서버에서 다시 받지 않고 이 값으로 버튼·수를 보여 준다 */
  const [likeOverrides, setLikeOverrides] = useState<Record<number, Pick<ItemRecommendation, "likeCount" | "likedByMe">>>({});
  const shown = recommendations.map((item) => ({ ...item, ...likeOverrides[item.id] }));
  const [message, setMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  /** 추천 카드에서 차단하면 그 카드가 빠지므로, 차단 알림은 카드 밖(이 목록)에서 띄운다 */
  const [toast, showToast] = useBToast();

  /** 확인 팝업에서 "사용하기"를 누르면 포인트를 쓰고 연다 */
  async function unlock(item: ItemRecommendation) {
    setConfirming(null);
    setUnlockingId(item.id);
    setMessage(null);
    try {
      await apiFetch(`/api/items/recommendations/${item.id}/unlock`, { method: "POST" });
      window.dispatchEvent(new Event(ITEM_COMMENTS_REFRESH_EVENT));
      router.refresh();
    } catch (error) {
      if (error instanceof ApiError && error.code === "INSUFFICIENT_POINT_BALANCE") {
        setMessage(`포인트가 부족해요. 호불호 평점에 후기를 처음 쓰면 ${REVIEW_REWARD_POINT}P를 받을 수 있어요.`);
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
    <section id="recommendations" className={styles.section}>
      <div className={`b-secbar ${styles.head}`}>
        <div>
          <h2 className="b-h-sec">
            추천 아이템 <span className="num">{recommendations.length}</span>
          </h2>
          <p className="b-mut b-fs-meta">
            잠긴 아이템은 100P로 열 수 있고, 낸 포인트는 추천한 사람에게 가요. 추천 많은 순이에요
          </p>
        </div>
        <button
          type="button"
          onClick={() => setFormOpen((open) => !open)}
          aria-expanded={formOpen}
          className={`b-btn b-btn-sm ${formOpen ? "b-btn-sec" : "b-btn-pri"}`}
        >
          {formOpen ? (
            "추천 닫기"
          ) : (
            <>
              <Icon name="plus" size={16} />
              아이템 추천하기
            </>
          )}
        </button>
      </div>

      {formOpen && asGuest && <LoginPrompt message="로그인하면 아이템을 추천할 수 있어요." anchor="recommendations" />}
      {formOpen && !asGuest && (
        <RecommendForm
          questionId={questionId}
          onCancel={() => setFormOpen(false)}
          onDone={() => {
            setFormOpen(false);
            router.refresh();
          }}
        />
      )}

      {message && (
        <p role="alert" className="b-note b-note-err">
          <Icon name="alert" size={16} />
          <span>{message}</span>
        </p>
      )}

      {recommendations.length === 0 ? (
        <div className="b-empty">
          <span className="b-empty-em" aria-hidden="true">
            <Icon name="item" />
          </span>
          <b>아직 추천이 없어요</b>
          <p>아는 아이템이 있다면 추천해 주세요.</p>
          {!formOpen && (
            <button type="button" className="b-btn b-btn-sec b-btn-sm" onClick={() => setFormOpen(true)}>
              아이템 추천하기
            </button>
          )}
        </div>
      ) : (
        <ul className={styles.list}>
          {shown.map((item) => (
            <li key={item.id} id={`recommendation-${item.id}`} className={styles.rec}>
              {item.locked ? (
                <LockedCard
                  item={item}
                  unlocking={unlockingId === item.id}
                  onUnlock={() => setConfirming(item)}
                />
              ) : (
                <OpenCard
                  item={item}
                  liking={likingIds.has(item.id)}
                  onToggleLike={() => toggleLike(item)}
                  onBlocked={showToast}
                  onComment={() => commentOnItem(item)}
                />
              )}
            </li>
          ))}
        </ul>
      )}
      {recommendations.some((item) => hasAdLabel(item.adDisclosures)) && (
        <p className="b-mut b-fs-meta">
          광고 표시는 추천한 사람이 직접 고른 내용이에요.
          {recommendations.some((item) => isAdminMarked(item.adDisclosures)) &&
            " ‘운영자 확인 광고’는 운영자가 붙인 표시로, 작성자가 끌 수 없어요."}
        </p>
      )}

      <BModal
        open={confirming !== null}
        onClose={() => setConfirming(null)}
        title="추천 아이템을 열까요?"
        actions={
          <>
            <button type="button" className="b-btn b-btn-sec" onClick={() => setConfirming(null)}>
              취소
            </button>
            <button
              type="button"
              className="b-btn b-btn-pri"
              onClick={() => {
                if (confirming) {
                  void unlock(confirming);
                }
              }}
            >
              {confirming?.unlockPrice}P 사용하기
            </button>
          </>
        }
      >
        <p className="b-sub b-fs-small">
          {confirming?.unlockPrice}P를 쓰면 이름·가격·판매처와 추천 이유를 볼 수 있어요. 한 번 연 아이템은 다시 결제하지 않아요.
        </p>
      </BModal>
      {toast}
    </section>
  );
}

/** 카드 맨 위의 광고 표시 태그 줄. 보여 줄 태그가 없으면 빈 줄도 남기지 않는다 */
function AdTagRow({ values }: { values: ItemRecommendation["adDisclosures"] }) {
  return hasAdLabel(values) ? (
    <p className={styles.tags}>
      <AdDisclosureTags values={values} />
    </p>
  ) : null;
}

/** 추천한 사람의 연령대·성별(등록할 때 복사한 값). 답하지 않았으면 그 알약은 없다 */
function TargetTags({ item }: { item: ItemRecommendation }) {
  return [item.targetAgeGroup, item.targetGender]
    .filter((label): label is string => Boolean(label))
    .map((label) => (
      <span key={label} className="b-tag">
        {label}
      </span>
    ));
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
      <span className={`b-thumb b-thumb-sq ${styles.thumb}`} aria-hidden="true">
        <Icon name="lock" size={28} />
      </span>
      <div className={styles.info}>
        <AdTagRow values={item.adDisclosures} />
        <p className={`b-mut b-fs-meta ${styles.by}`}>
          <span>
            {item.authorNickname}님의 추천 · 추천해요 <span className="num">{item.likeCount}</span>
          </span>
          <TargetTags item={item} />
        </p>
        <b className={styles.name}>이름·가격·판매처가 가려져 있어요</b>
        {/* 가려진 추천 이유 자리. 흐린 글자로 두되, 실제 내용이 아니라서 스크린 리더에서는 뺀다 */}
        <p className={`b-sub b-blur ${styles.desc}`} aria-hidden="true">
          추천한 이유와 어떤 점이 질문과 잘 맞는지는 아이템을 연 뒤에 볼 수 있어요.
        </p>
        <AdDisclosureNote values={item.adDisclosures} />
        <p className="b-mut b-fs-meta">열어 보면 이 아이템을 추천할 수 있어요</p>
        <button type="button" onClick={onUnlock} disabled={unlocking} className={`b-btn b-btn-brand ${styles.cta}`}>
          <Icon name="unlock" size={16} />
          {unlocking ? "여는 중..." : `${item.unlockPrice}P로 열기`}
        </button>
      </div>
    </>
  );
}

/** 연 카드의 [댓글 달기]. 댓글 입력칸은 하나라 그 칸으로 옮겨 초점을 두고, 위에 대상 알약을 붙인다 */
function commentOnItem(item: ItemRecommendation) {
  if (!item.title) {
    return;
  }
  const detail: ItemCommentTarget = { itemId: item.id, itemTitle: item.title };
  window.dispatchEvent(new CustomEvent(ITEM_COMMENT_TARGET_EVENT, { detail }));
  document.getElementById("comments")?.scrollIntoView({ behavior: "smooth", block: "start" });
  // focus()가 스크롤을 다시 일으키면 부드러운 이동이 끊기고 scroll-margin-top이 무시되므로 막는다
  document.getElementById("item-comment-input")?.focus({ preventScroll: true });
}

function OpenCard({
  item,
  liking,
  onToggleLike,
  onBlocked,
  onComment,
}: {
  item: ItemRecommendation;
  liking: boolean;
  onToggleLike: () => void;
  onBlocked: (message: string) => void;
  onComment: () => void;
}) {
  return (
    <>
      {item.imageUrl ? (
        <span className={`b-thumb b-thumb-sq ${styles.thumb}`}>
          {/* 사용자가 입력한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없다 */}
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={item.imageUrl} alt={item.title ?? "추천 아이템"} width={200} height={200} />
        </span>
      ) : (
        <span className={`b-thumb b-thumb-sq ${styles.thumb}`} aria-hidden="true">
          <Icon name="image" size={28} />
        </span>
      )}
      {/* 왼쪽은 이름·판매처·태그·이유와 추천해요·차단·신고, 오른쪽 기둥은 가격과 상품 보러가기 */}
      <div className={styles.split}>
        <div className={styles.info}>
          <AdTagRow values={item.adDisclosures} />
          {/* 이름 위에 누가 추천했는지. 판매처(사이트)는 오른쪽 가격 옆에 둔다 */}
          <p className={`b-mut b-fs-meta ${styles.by}`}>
            <span>{item.authorNickname}님의 추천</span>
            <TargetTags item={item} />
            {item.mine && <span className="b-tag b-tag-p">내 추천</span>}
          </p>
          <h3 className={styles.name}>{item.title}</h3>
          {item.tags && item.tags.length > 0 && (
            <ul aria-label="아이템 특징" className={styles.tags}>
              {item.tags.map((tag) => (
                <li key={tag} className="b-tag">
                  {tag}
                </li>
              ))}
            </ul>
          )}
          <p className={`b-sub ${styles.desc}`}>{item.description}</p>
          <AdDisclosureNote values={item.adDisclosures} />
          <div className={styles.actions}>
            {item.mine ? (
              <>
                <span className="b-sub b-fs-small">
                  추천해요 <span className="num">{item.likeCount}</span>
                </span>
                <span className="b-mut b-fs-meta">내 추천은 추천할 수 없어요</span>
              </>
            ) : (
              <button
                type="button"
                onClick={onToggleLike}
                disabled={liking}
                aria-pressed={item.likedByMe}
                className="b-vote"
              >
                <Icon name="thumb-up" size={16} />
                추천해요 <span className="num">{item.likeCount}</span>
              </button>
            )}
            {!item.mine && (
              <BlockButton
                nickname={item.authorNickname}
                path={`/api/items/recommendations/${item.id}/block-author`}
                onBlocked={onBlocked}
              />
            )}
            {!item.mine && (
              <ReportButton
                className="b-btn b-btn-ghost b-btn-sm"
                reported={item.accusedByMe}
                target={{ label: `${item.authorNickname} 님의 추천 아이템`, path: `/api/items/recommendations/${item.id}/accuses` }}
              />
            )}
            <button type="button" className="b-btn b-btn-sec b-btn-sm" onClick={onComment}>
              <Icon name="comment" size={14} />
              댓글 달기
            </button>
          </div>
        </div>
        <div className={styles.side}>
          {/* 가격 왼쪽에 판매처(사이트)를 작게 */}
          {(item.seller || item.price !== null) && (
            <p className={styles.priceRow}>
              {item.seller && <span className="b-mut b-fs-small">{item.seller}</span>}
              {item.price !== null && <b className={`num ${styles.price}`}>{formatPrice(item.price)}</b>}
            </p>
          )}
          {item.linkUrl && (
            <a href={item.linkUrl} target="_blank" rel="noopener noreferrer" className={`b-btn b-btn-pri ${styles.shop}`}>
              상품 보러가기
              <Icon name="arrow-right" size={16} />
            </a>
          )}
        </div>
      </div>
    </>
  );
}
