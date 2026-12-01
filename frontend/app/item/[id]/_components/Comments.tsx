"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import styles from "@/app/item/[id]/_components/Comments.module.css";
import { formatDate } from "@/app/item/_lib/format";
import type { ItemComment, ItemCommentSort } from "@/app/item/_lib/types";
import { useBToast } from "@/components/BToast";
import ReportModal, { type ReportTarget } from "@/components/ReportModal";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";

type CommentsProps = {
  questionId: number;
  commentCount: number;
  /** 서버에서 받은 첫 페이지(최신 댓글) */
  initialPage: PageResponse<ItemComment>;
  pageSize: number;
};

// 댓글 목록(최신순·공감순, 대댓글은 오래된 순)과 작성·답글·공감.
// 첫 페이지는 서버에서 받고, "더 보기"와 작성 후 새로 고침은 apiFetch로 직접 부른다.
// 쓰기 요청에서 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다.
// 댓글·답글마다 "신고"를 두고, 신고 모달(components/ReportModal.tsx) 하나를 같이 쓴다. 내 댓글에는 신고가 없다.
// 이미 신고한 댓글(서버의 accusedByMe, 또는 이 화면에서 접수함)은 누를 수 없는 "신고함"으로 보인다.
export default function Comments({
  questionId,
  commentCount,
  initialPage,
  pageSize,
}: CommentsProps) {
  const router = useRouter();
  const [comments, setComments] = useState(initialPage.content);
  const [page, setPage] = useState(initialPage.page);
  const [hasNext, setHasNext] = useState(initialPage.hasNext);
  const [loadingMore, setLoadingMore] = useState(false);
  const [sort, setSort] = useState<ItemCommentSort>("latest");
  /** 신고 모달에 넘길 대상. null이면 닫혀 있다 */
  const [reportTarget, setReportTarget] = useState<ReportTarget | null>(null);
  /** 신고 모달을 연 댓글 id */
  const [reportingId, setReportingId] = useState<number | null>(null);
  /** 이 화면에서 신고를 접수한(또는 이미 신고했다고 들은) 댓글 id */
  const [reportedIds, setReportedIds] = useState<ReadonlySet<number>>(() => new Set());
  const [toast, showToast] = useBToast();

  function markReported(message: string) {
    if (reportingId !== null) {
      setReportedIds((current) => new Set(current).add(reportingId));
    }
    showToast(message);
  }

  function isReported(comment: ItemComment) {
    return comment.accusedByMe || reportedIds.has(comment.id);
  }

  function fetchPage(nextSort: ItemCommentSort, nextPage: number) {
    return apiFetch<PageResponse<ItemComment>>(
      `/api/items/${questionId}/comments?sort=${nextSort}&page=${nextPage}&size=${pageSize}`,
      { redirectOnUnauthorized: false },
    );
  }

  /** 정렬을 바꾸거나 새로 고칠 때 첫 페이지부터 다시 받는다 */
  async function loadFirst(nextSort: ItemCommentSort) {
    const first = await fetchPage(nextSort, 0);
    setSort(nextSort);
    setComments(first.content);
    setPage(first.page);
    setHasNext(first.hasNext);
  }

  async function loadMore() {
    setLoadingMore(true);
    try {
      const next = await fetchPage(sort, page + 1);
      setComments((current) => [...current, ...next.content]);
      setPage(next.page);
      setHasNext(next.hasNext);
    } finally {
      setLoadingMore(false);
    }
  }

  /** 새 댓글이 보이도록 최신순 첫 페이지부터 다시 받는다. 위쪽 댓글 수도 맞추려고 서버 화면도 새로 고친다 */
  async function reload() {
    await loadFirst("latest");
    router.refresh();
  }

  /** 공감·취소. 화면을 먼저 바꾸고, 실패하면 되돌린다 */
  async function toggleLike(target: ItemComment) {
    const update = (liked: boolean) =>
      setComments((current) =>
        current.map((comment) => applyLike(comment, target.id, liked)),
      );
    update(!target.likedByMe);
    try {
      await apiFetch(`/api/items/comments/${target.id}/likes`, {
        method: target.likedByMe ? "DELETE" : "POST",
      });
    } catch {
      update(target.likedByMe);
    }
  }

  function report(comment: ItemComment) {
    setReportingId(comment.id);
    setReportTarget({ label: `${comment.authorNickname} 님의 댓글`, path: `/api/items/comments/${comment.id}/accuses` });
  }

  return (
    <section id="comments" className={styles.section}>
      <div className={`b-secbar ${styles.head}`}>
        <h2 className="b-h-sec">
          댓글 <span className="num">{commentCount}</span>
        </h2>
        <div role="group" aria-label="댓글 정렬" className="b-seg">
          {([
            { slug: "likes", name: "공감순" },
            { slug: "latest", name: "최신순" },
          ] as const).map((option) => (
            <button
              key={option.slug}
              type="button"
              onClick={() => loadFirst(option.slug)}
              aria-pressed={sort === option.slug}
            >
              {option.name}
            </button>
          ))}
        </div>
      </div>

      <CommentForm questionId={questionId} placeholder="궁금한 점이나 의견을 남겨 주세요" onDone={reload} />

      {comments.length === 0 ? (
        <div className="b-empty">
          <b>아직 댓글이 없어요</b>
          <p>첫 댓글을 남겨 보세요.</p>
        </div>
      ) : (
        <ul className={`b-thread ${styles.thread}`}>
          {comments.map((comment) => (
            <CommentItem
              key={comment.id}
              questionId={questionId}
              comment={comment}
              onLike={toggleLike}
              onReport={report}
              isReported={isReported}
              onReplied={reload}
            />
          ))}
        </ul>
      )}

      {hasNext && (
        <button
          type="button"
          onClick={loadMore}
          disabled={loadingMore}
          className={`b-btn b-btn-sec b-btn-block ${styles.more}`}
        >
          {loadingMore ? (
            <span className="b-loading" role="status" aria-label="불러오는 중">
              <i />
              <i />
              <i />
            </span>
          ) : (
            "댓글 더 보기"
          )}
        </button>
      )}

      <ReportModal
        target={reportTarget}
        onClose={() => setReportTarget(null)}
        onDone={() => markReported("신고를 접수했어요")}
        onAlreadyReported={() => markReported("이미 신고한 글이에요")}
      />
      {toast}
    </section>
  );
}

function applyLike(comment: ItemComment, targetId: number, liked: boolean): ItemComment {
  if (comment.id === targetId) {
    return {
      ...comment,
      likedByMe: liked,
      likeCount: comment.likeCount + (liked ? 1 : -1),
    };
  }
  return {
    ...comment,
    replies: comment.replies.map((reply) => applyLike(reply, targetId, liked)),
  };
}

function CommentItem({
  questionId,
  comment,
  onLike,
  onReport,
  isReported,
  onReplied,
}: {
  questionId: number;
  comment: ItemComment;
  onLike: (comment: ItemComment) => void;
  onReport: (comment: ItemComment) => void;
  isReported: (comment: ItemComment) => boolean;
  onReplied: () => Promise<void>;
}) {
  const [replying, setReplying] = useState(false);

  return (
    <li className="b-cm">
      <CommentBody comment={comment} />
      <div className="b-cm-m">
        <LikeButton comment={comment} onLike={onLike} />
        <button type="button" onClick={() => setReplying((open) => !open)} aria-expanded={replying}>
          {replying ? "답글 취소" : "답글 달기"}
        </button>
        <ReportAction comment={comment} reported={isReported(comment)} onReport={onReport} />
      </div>

      {replying && (
        <div className={styles.replyForm}>
          <CommentForm
            questionId={questionId}
            parentId={comment.id}
            placeholder="답글을 입력해 주세요"
            onDone={async () => {
              setReplying(false);
              await onReplied();
            }}
          />
        </div>
      )}

      {comment.replies.length > 0 && (
        <ul className={styles.replies}>
          {comment.replies.map((reply) => (
            <li key={reply.id} className="b-cm b-cm-re">
              <CommentBody comment={reply} />
              <div className="b-cm-m">
                <LikeButton comment={reply} onLike={onLike} />
                <ReportAction comment={reply} reported={isReported(reply)} onReport={onReport} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

function CommentBody({ comment }: { comment: ItemComment }) {
  return (
    <>
      <p className="b-cm-w">
        <span>{comment.authorNickname}</span>
        <time className="b-mut num">{formatDate(comment.createdAt)}</time>
      </p>
      <p className="b-cm-body">{comment.content}</p>
    </>
  );
}

function LikeButton({
  comment,
  onLike,
}: {
  comment: ItemComment;
  onLike: (comment: ItemComment) => void;
}) {
  return (
    <button type="button" onClick={() => onLike(comment)} aria-pressed={comment.likedByMe}>
      공감 <span className="num">{comment.likeCount}</span>
    </button>
  );
}

function CommentForm({
  questionId,
  parentId,
  placeholder,
  onDone,
}: {
  questionId: number;
  parentId?: number;
  placeholder: string;
  onDone: () => Promise<void>;
}) {
  const [content, setContent] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!content.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch(`/api/items/${questionId}/comments`, {
        method: "POST",
        body: { parentId: parentId ?? null, content: content.trim() },
      });
      setContent("");
      await onDone();
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught.fieldMessage("content") ?? caught.message);
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form onSubmit={submit} className={styles.form}>
      <div className="b-cbox">
        {/* 한 줄 입력이라 Enter로 바로 등록된다 */}
        <input
          type="text"
          value={content}
          onChange={(event) => setContent(event.target.value)}
          placeholder={placeholder}
          maxLength={500}
          aria-label={parentId ? "답글 내용" : "댓글 내용"}
          aria-invalid={error ? true : undefined}
          className={`b-input ${styles.input}`}
        />
        <button type="submit" disabled={submitting || !content.trim()} className="b-btn b-btn-pri">
          등록
        </button>
      </div>
      {error && (
        <p role="alert" className="b-err">
          {error}
        </p>
      )}
    </form>
  );
}

/** 댓글의 신고 버튼. 내 댓글이면 없고, 이미 신고했으면 누를 수 없는 "신고함"이다 */
function ReportAction({
  comment,
  reported,
  onReport,
}: {
  comment: ItemComment;
  reported: boolean;
  onReport: (comment: ItemComment) => void;
}) {
  if (comment.mine) {
    return null;
  }
  if (reported) {
    return (
      <button type="button" disabled>
        신고함
      </button>
    );
  }
  return (
    <button type="button" onClick={() => onReport(comment)}>
      신고
    </button>
  );
}
