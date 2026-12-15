"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import Comments from "@/app/lookup/_components/Comments";
import styles from "@/app/lookup/_components/OpinionCard.module.css";
import OpinionEditForm from "@/app/lookup/_components/OpinionEditForm";
import type { MemeOpinion, MemeVote, MemeVoteResult } from "@/app/lookup/_lib/types";
import Icon from "@/components/Icon";
import ReportButton from "@/components/ReportButton";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type OpinionCardProps = {
  opinion: MemeOpinion;
  /** 작성자가 남긴 사용 예시. 아직 따로 저장하지 않아 넘기는 곳이 없고, 없으면 칸을 보이지 않는다 */
  examples?: string[];
  // 주면 뜻 제목이 의견 상세로 가는 링크가 된다.
  detailHref?: string;
  /** 의견을 지운 뒤 갈 주소. 의견 상세에서만 준다(결과 화면은 그 자리에서 다시 그린다) */
  listHref?: string;
  /** 액세스 토큰 없이 그렸는지(renderedAsGuest). 로그인을 확인하면 화면이 곧 다시 그려진다 */
  asGuest?: boolean;
};

const VOTES = [
  { type: "agree", label: "동의", icon: "thumb-up" },
  { type: "disagree", label: "비동의", icon: "thumb-down" },
] as const;

// 밈 검색 - 결과의 의견 카드. 결과 화면과 의견 상세 화면에서 함께 쓴다.
// 뜻(제목) → 설명 → 사용 예시 → 동의/비동의 → 댓글 순서로 놓는다.
// 댓글은 결과 화면에서는 눌러서 펼치고(의견이 여러 개라 화면이 길어진다), 의견 상세에서는 처음부터 펼쳐 둔다.
export default function OpinionCard({ opinion, examples = [], detailHref, listHref, asGuest = false }: OpinionCardProps) {
  const router = useRouter();
  /**
   * 이 화면에서 투표한 결과. 서버에서 의견을 새로 받으면(opinion이 바뀌면) 버리고 새 값을 쓴다.
   * Next가 화면 상태를 기억해 두므로, 값만 들고 있으면 다른 화면에서 투표를 바꾸고 돌아왔을 때 옛 투표가 보인다
   */
  const [voted, setVoted] = useState<{ opinion: MemeOpinion; result: MemeVoteResult } | null>(null);
  const vote: MemeVoteResult = voted?.opinion === opinion ? voted.result : opinion;
  /** 투표나 삭제 요청을 보내는 중 */
  const [voting, setVoting] = useState(false);
  /** 투표하거나 댓글을 쓴 뒤 화면을 새로 받는 중. 이때 다음 투표를 받으면 그 투표 전에 읽은 값이 잠깐 보인다 */
  const [refreshing, startRefresh] = useTransition();
  const busy = voting || refreshing;
  const [message, setMessage] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [commentsOpen, setCommentsOpen] = useState(!detailHref);
  /** 댓글을 받거나 쓰고 지운 뒤의 수. 댓글을 펼친 동안은 이 수가 최신이고, 접었으면 voted처럼 의견을 새로 받을 때 버린다 */
  const [counted, setCounted] = useState<{ opinion: MemeOpinion; count: number } | null>(null);
  const commentCount = counted && (commentsOpen || counted.opinion === opinion) ? counted.count : opinion.commentCount;

  /** 누른 쪽에 투표한다. 이미 투표한 쪽이면 취소한다. 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다 */
  async function change(type: MemeVote) {
    if (busy) return;
    setVoting(true);
    setMessage(null);
    const path = `/api/lookup/interpretations/${opinion.id}/vote`;
    try {
      // 그사이 다른 사람이 투표했을 수 있어, 화면에서 더하고 빼지 않고 응답의 수를 쓴다
      const result =
        vote.myVote === type
          ? await apiFetch<MemeVoteResult>(path, { method: "DELETE" })
          : await apiFetch<MemeVoteResult>(path, { method: "PUT", body: { type } });
      setVoted({ opinion, result });
      // 상세에서 투표하면 기억해 둔 목록 화면도 새로 받게 한다. 목록에서는 순서가 바로 바뀌어 헷갈리므로 하지 않는다.
      // 로그인을 확인해 다시 그리는 중이었다면, 투표하기 전에 읽은 값으로 덮일 수 있어 한 번 더 받는다
      if (!detailHref || asGuest) {
        startRefresh(() => router.refresh());
      }
    } catch (error) {
      if (!(error instanceof ApiError)) {
        throw error;
      }
      if (error.status !== 401) {
        setMessage(error.status === 404 ? "지금은 볼 수 없는 의견이에요." : error.message);
      }
    } finally {
      setVoting(false);
    }
  }

  /** 내 의견 삭제. 다른 사람의 반응이 있으면 서버가 막고, 그 이유를 보인다 */
  async function remove() {
    if (busy || !window.confirm("의견을 삭제할까요? 되돌릴 수 없고, 남은 의견이 없으면 문서도 함께 사라져요.")) return;
    setVoting(true);
    setMessage(null);
    try {
      await apiFetch(`/api/lookup/interpretations/${opinion.id}`, { method: "DELETE" });
      // 지운 의견이 화면에서 사라질 때까지 다시 누르지 못하게 한다
      startRefresh(() => {
        if (listHref) {
          router.replace(listHref);
        }
        router.refresh();
      });
    } catch (error) {
      if (error instanceof ApiError && error.status !== 401) {
        setMessage(error.message);
      }
    } finally {
      setVoting(false);
    }
  }

  if (editing) {
    return (
      <article className={`card ${styles.card}`}>
        <OpinionEditForm opinion={opinion} onClose={() => setEditing(false)} />
      </article>
    );
  }

  return (
    <article className={`card ${styles.card}`}>
      <header className={styles.head}>
        <div className={styles.headText}>
          <h3 className={styles.meaning}>
            {detailHref ? <Link href={detailHref}>{opinion.meaning}</Link> : opinion.meaning}
          </h3>
          <p className={styles.agree}>
            동의자 <b className="text-pink num">{vote.agreeCount}</b>명
            {opinion.updatedAt !== opinion.createdAt && " · (수정됨)"}
          </p>
        </div>
        <p className={styles.author}>
          <span className="avatar avatar-sm" aria-hidden="true">
            {opinion.authorNickname.slice(0, 1)}
          </span>
          {opinion.authorNickname}
        </p>
      </header>

      <p className={styles.description}>{opinion.content}</p>

      {examples.length > 0 && (
        <ul aria-label="사용 예시" className={`quote ${styles.examples}`}>
          {examples.map((example) => (
            <li key={example}>{example}</li>
          ))}
        </ul>
      )}

      <div className={styles.votes}>
        {VOTES.map(({ type, label, icon }) => (
          <button
            key={type}
            type="button"
            className="btn btn-secondary btn-sm"
            aria-pressed={vote.myVote === type}
            // disabled로 막으면 키보드로 누른 뒤 초점이 사라진다
            aria-disabled={busy || undefined}
            onClick={() => change(type)}
          >
            <Icon name={icon} size={16} /> {label}
          </button>
        ))}
        {message && (
          <span role="alert" className="field-error">
            {message}
          </span>
        )}
        {opinion.mine ? (
          <span className={styles.mine}>
            <button type="button" className="action" onClick={() => setEditing(true)}>
              수정
            </button>
            <button type="button" className="action" aria-disabled={busy || undefined} onClick={remove}>
              삭제
            </button>
          </span>
        ) : (
          <ReportButton
            className={`action ${styles.report}`}
            reported={opinion.accusedByMe}
            target={{
              label: `${opinion.authorNickname} 님의 의견`,
              path: `/api/lookup/interpretations/${opinion.id}/accuses`,
            }}
          >
            <Icon name="flag" size={16} /> 신고
          </ReportButton>
        )}
      </div>

      <section className={styles.comments} aria-label="댓글">
        {detailHref ? (
          <button
            type="button"
            className="btn btn-soft btn-sm"
            aria-expanded={commentsOpen}
            onClick={() => setCommentsOpen((open) => !open)}
          >
            <Icon name="comment" size={14} strokeWidth={2} />
            댓글 {commentCount}개
            <Icon name="chevron-down" size={14} strokeWidth={2} className={styles.chevron} />
          </button>
        ) : (
          <h4 className={styles.commentsTitle}>
            댓글
            {commentCount > 0 && <span className="section-count">{commentCount}</span>}
          </h4>
        )}
        {commentsOpen && (
          <Comments
            // 로그인을 확인해 다시 그리면 댓글도 다시 받아 내 댓글과 공감이 보이게 한다
            key={asGuest ? "guest" : "viewer"}
            opinionId={opinion.id}
            onCount={(count, changed) => {
              setCounted({ opinion, count });
              // 상세에서 쓰거나 지우면 기억해 둔 목록 화면의 댓글 수도 새로 받게 한다
              if (changed && !detailHref) {
                startRefresh(() => router.refresh());
              }
            }}
          />
        )}
      </section>
    </article>
  );
}
