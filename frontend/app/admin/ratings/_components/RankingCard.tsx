"use client";

import { useEffect, useState } from "react";
import { formatCount } from "@/app/admin/_lib/format";
import type { AdminRatingContent, AdminRatingTrait, AdminRatingTraits } from "@/app/admin/ratings/_lib/types";
import styles from "@/app/admin/ratings/page.module.css";
import Icon, { type IconName } from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";

// 참여도 순위 카드. 참여자(좋아요 + 싫어요) 많은 공개 콘텐츠를 이전·다음 순위로 넘겨 보고,
// 지금 보는 콘텐츠에 좋아요·싫어요한 회원의 특성(항목마다 가장 많은 값)을 아래 두 단에 보인다.
// 특성은 넘길 때마다 받고, 한 번 받은 콘텐츠는 다시 받지 않는다.
export default function RankingCard({ ranking }: { ranking: AdminRatingContent[] }) {
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [traits, setTraits] = useState<Record<number, AdminRatingTraits>>({});
  const [failedId, setFailedId] = useState<number | null>(null);
  const [attempt, setAttempt] = useState(0);
  // 처음이거나, 보던 콘텐츠가 순위에서 빠지면(숨긴 경우) 1위를 보인다
  const found = ranking.findIndex((content) => content.id === selectedId);
  const index = found === -1 ? 0 : found;
  const content = ranking.at(index);
  const loaded = content ? traits[content.id] : undefined;
  // 순위 목록은 새로 받을 때마다(필터·페이지 이동, 숨긴 뒤 새로고침) 새 객체로 온다.
  // 객체에 기대면 같은 콘텐츠인데도 받던 특성을 버리고 다시 요청하므로 id에만 기댄다
  const contentId = content?.id;

  useEffect(() => {
    if (contentId === undefined || traits[contentId]) return;
    let ignore = false;
    const id = contentId;
    apiFetch<AdminRatingTraits>(`/api/admin/ratings/contents/${id}/traits`).then(
      (result) => {
        if (ignore) return;
        setTraits((previous) => ({ ...previous, [id]: result }));
        setFailedId(null);
      },
      () => {
        if (!ignore) setFailedId(id);
      },
    );
    return () => {
      ignore = true;
    };
  }, [contentId, traits, attempt]);

  if (!content) {
    return (
      <div className="card">
        <p className="empty">아직 좋아요·싫어요가 달린 공개 콘텐츠가 없어요</p>
      </div>
    );
  }

  const failed = failedId === content.id;
  const retry = () => {
    setFailedId(null);
    setAttempt(attempt + 1);
  };

  return (
    // 순위별 콘텐츠와 그 콘텐츠의 참여자 특성은 같은 콘텐츠를 가리키므로 한 카드로 묶는다.
    <div className="card">
      <section aria-label="참여도 순위별 콘텐츠" className={styles.ranking}>
        <div className={styles.rankingText}>
          <p className={styles.rankingLabel}>
            <span className="badge badge-ink">참여도 {index + 1}위</span>
            <span>/ 상위 {ranking.length}개</span>
          </p>
          <h3 className={styles.rankingTitle}>{content.title}</h3>
          <p className={styles.rankingCount}>
            참여자 {formatCount(content.participantCount)}명 = 좋아요 {formatCount(content.likeCount)}명 + 싫어요{" "}
            {formatCount(content.dislikeCount)}명
            <br />
            <span className={styles.rankingBasis}>
              ({content.categoryLabel} · {content.subcategoryLabel} · 공개 콘텐츠 중 참여자 수 내림차순)
            </span>
          </p>
        </div>
        <div className={styles.rankingNav}>
          <RankButton direction="prev" disabled={index === 0} onClick={() => setSelectedId(ranking[index - 1].id)} />
          <RankButton
            direction="next"
            disabled={index === ranking.length - 1}
            onClick={() => setSelectedId(ranking[index + 1].id)}
          />
        </div>
      </section>
      <div className={styles.traits}>
        <TraitPanel
          icon="thumb-up"
          title="좋아요한 사람 · 특성 TOP5"
          basis={`좋아요 후기 ${formatCount(content.likeCount)}개 기준 · 탈퇴 회원과 답하지 않은 회원은 세지 않습니다`}
          traits={loaded?.like}
          failed={failed}
          onRetry={retry}
        />
        <TraitPanel
          icon="thumb-down"
          title="싫어요한 사람 · 특성 TOP5"
          basis={`싫어요 후기 ${formatCount(content.dislikeCount)}개 기준 · 탈퇴 회원과 답하지 않은 회원은 세지 않습니다`}
          traits={loaded?.dislike}
          failed={failed}
          onRetry={retry}
        />
      </div>
    </div>
  );
}

function RankButton({
  direction,
  disabled,
  onClick,
}: {
  direction: "prev" | "next";
  disabled: boolean;
  onClick: () => void;
}) {
  return (
    <button type="button" disabled={disabled} className="btn btn-secondary btn-sm" onClick={onClick}>
      {direction === "prev" && <Icon name="chevron-left" size={14} strokeWidth={2} />}
      {direction === "prev" ? "이전 순위" : "다음 순위"}
      {direction === "next" && <Icon name="chevron-right" size={14} strokeWidth={2} />}
    </button>
  );
}

function TraitPanel({
  icon,
  title,
  basis,
  traits,
  failed,
  onRetry,
}: {
  icon: IconName;
  title: string;
  // 어떤 회원들의 정보를 기준으로 했는지
  basis: string;
  // 아직 받지 못했으면 undefined
  traits: AdminRatingTrait[] | undefined;
  failed: boolean;
  onRetry: () => void;
}) {
  return (
    <section className={styles.trait}>
      <h3 className={styles.traitTitle}>
        <Icon name={icon} size={16} />
        {title}
      </h3>
      <p className={styles.traitBasis}>{basis}</p>
      {failed ? (
        <p className={`field-hint ${styles.traitList}`}>
          특성을 불러오지 못했어요.{" "}
          <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry}>
            다시 시도
          </button>
        </p>
      ) : !traits ? (
        <p className={`field-hint ${styles.traitList}`}>불러오는 중...</p>
      ) : (
        // 순위 사이는 가로선으로 구분한다. 답한 회원이 없는 항목은 값 대신 "-"를 둔다
        <ol className={styles.traitList}>
          {traits.map((trait, index) => (
            <li key={trait.attribute} className={styles.traitRow}>
              <span className={`num ${styles.traitRank}`}>{index + 1}</span>
              <span className={styles.traitName}>
                {trait.label} · {trait.value ?? "-"}
              </span>
              <span className={styles.traitCount}>{trait.value === null ? "" : `${formatCount(trait.count)}명`}</span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
