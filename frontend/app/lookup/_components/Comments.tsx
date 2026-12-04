"use client";

import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import styles from "@/app/lookup/_components/OpinionCard.module.css";
import { formatDateTime } from "@/app/lookup/_lib/format";
import type { MemeComment } from "@/app/lookup/_lib/types";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import ReportButton from "@/components/ReportButton";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";

const PAGE_SIZE = 10;
/** 댓글 글자 수 한도. 백엔드 CreateMemeCommentRequest와 같다 */
const MAX_LENGTH = 500;

type CommentsProps = {
  opinionId: number;
  /** 댓글 수가 바뀌면 부른다(대댓글은 세지 않는다). changed는 이 화면에서 쓰거나 지워서 바뀌었는지 */
  onCount: (count: number, changed: boolean) => void;
};

// 의견의 댓글: 쓰기, 대댓글, 공감, 내 댓글 수정·삭제, 신고. 최신순이고 대댓글은 댓글마다 오래된 순이다.
// 화면에 나타날 때마다 첫 페이지부터 다시 받는다. Next가 기억해 둔 화면으로 돌아왔을 때도 최신 댓글이 보인다.
// 쓰기 요청에서 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다.
export default function Comments({ opinionId, onCount }: CommentsProps) {
  const [comments, setComments] = useState<MemeComment[]>([]);
  const [hasNext, setHasNext] = useState(false);
  const [status, setStatus] = useState<"loading" | "idle" | "error" | "gone">("loading");
  const [toast, showToast] = useBToast();
  const total = useRef(0);
  /** 지금 화면의 댓글. 요청을 기다린 뒤에 최신 목록을 읽을 때 쓴다 */
  const commentsRef = useRef(comments);
  const onCountRef = useRef(onCount);
  /** 공감 요청이 끝나지 않은 댓글. 빠르게 여러 번 눌러 공감·취소가 뒤섞이지 않게 한다 */
  const liking = useRef(new Set<number>());

  useEffect(() => {
    onCountRef.current = onCount;
    commentsRef.current = comments;
  });

  function changeTotal(next: number, changed: boolean) {
    total.current = next;
    onCountRef.current(next, changed);
  }

  function fetchPage(page: number) {
    return apiFetch<PageResponse<MemeComment>>(
      `/api/lookup/interpretations/${opinionId}/comments?page=${page}&size=${PAGE_SIZE}`,
      { redirectOnUnauthorized: false },
    );
  }

  useEffect(() => {
    let active = true;
    fetchPage(0)
      .then((page) => {
        if (!active) return;
        setComments(page.content);
        setHasNext(page.hasNext);
        setStatus("idle");
        changeTotal(page.totalElements, false);
      })
      .catch((error: unknown) => {
        if (active) setStatus(failure(error));
      });
    return () => {
      active = false;
    };
    // 의견이 바뀌거나 화면이 다시 나타날 때만 받는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [opinionId]);

  /** 이어서 받는다. 쓰거나 지워서 수가 바뀌었어도 빠지는 댓글이 없도록 지금 가진 수로 페이지를 정하고, 겹치는 댓글은 버린다 */
  async function loadMore() {
    if (status === "loading") return;
    setStatus("loading");
    const totalBefore = total.current;
    try {
      let page = Math.floor(comments.length / PAGE_SIZE);
      for (;;) {
        const next = await fetchPage(page);
        const fresh = next.content.filter((comment) => !comments.some((old) => old.id === comment.id));
        if (fresh.length > 0 || !next.hasNext) {
          setComments((current) => [...current, ...fresh]);
          setHasNext(next.hasNext);
          // 받는 동안 쓰거나 지웠으면 그 전에 센 수일 수 있어 쓰지 않는다
          if (total.current === totalBefore) {
            changeTotal(next.totalElements, false);
          }
          break;
        }
        page += 1;
      }
      setStatus("idle");
    } catch (error) {
      setStatus(failure(error));
    }
  }

  async function write(content: string, parentId: number | null) {
    const created = await apiFetch<MemeComment>(`/api/lookup/interpretations/${opinionId}/comments`, {
      method: "POST",
      body: { parentId, content },
    });
    if (parentId === null) {
      setComments((current) => [created, ...current]);
      changeTotal(total.current + 1, true);
    } else {
      setComments((current) =>
        current.map((comment) =>
          comment.id === parentId ? { ...comment, replies: [...comment.replies, created] } : comment,
        ),
      );
    }
  }

  async function edit(target: MemeComment, content: string) {
    const updated = await apiFetch<MemeComment>(`/api/lookup/comments/${target.id}`, { method: "PATCH", body: { content } });
    setComments((current) =>
      update(current, target.id, (comment) => ({ ...comment, content: updated.content, updatedAt: updated.updatedAt })),
    );
  }

  async function remove(target: MemeComment) {
    if (!window.confirm("댓글을 삭제할까요?")) return;
    try {
      await apiFetch(`/api/lookup/comments/${target.id}`, { method: "DELETE" });
      // 응답을 기다리는 동안 쓰거나 고친 댓글이 사라지지 않게 최신 목록에서 지운다
      const latest = commentsRef.current;
      setComments((current) => withoutComment(current, target.id));
      if (withoutComment(latest, target.id).length < latest.length) {
        changeTotal(total.current - 1, true);
      }
      showToast("댓글을 삭제했어요");
    } catch (error) {
      notify(error);
    }
  }

  /** 공감·취소. 화면을 먼저 바꾸고, 실패하면 되돌린다 */
  async function toggleLike(target: MemeComment) {
    if (liking.current.has(target.id)) return;
    liking.current.add(target.id);
    const show = (liked: boolean) =>
      setComments((current) =>
        update(current, target.id, (comment) => ({
          ...comment,
          likedByMe: liked,
          likeCount: target.likeCount + (liked === target.likedByMe ? 0 : liked ? 1 : -1),
        })),
      );
    show(!target.likedByMe);
    try {
      await apiFetch(`/api/lookup/comments/${target.id}/likes`, { method: target.likedByMe ? "DELETE" : "POST" });
    } catch (error) {
      show(target.likedByMe);
      notify(error);
    } finally {
      liking.current.delete(target.id);
    }
  }

  function notify(error: unknown) {
    if (error instanceof ApiError && error.status !== 401) {
      showToast(error.message);
    }
  }

  if (status === "gone") {
    return <p className={styles.commentState}>지금은 볼 수 없는 의견이에요.</p>;
  }

  const actions: CommentActions = { onLike: toggleLike, onEdit: edit, onDelete: remove };

  return (
    <>
      <CommentForm label="댓글" placeholder="댓글을 입력하세요" onSubmit={(content) => write(content, null)} />

      {comments.length > 0 && (
        <ul className={`list-divided ${styles.commentList}`}>
          {comments.map((comment) => (
            <CommentItem
              key={comment.id}
              comment={comment}
              actions={actions}
              onReply={(content) => write(content, comment.id)}
            />
          ))}
        </ul>
      )}

      {status === "loading" && <p className={styles.commentState}>불러오는 중...</p>}
      {status === "error" && (
        <p role="alert" className={styles.commentState}>
          댓글을 불러오지 못했어요.
        </p>
      )}
      {status !== "loading" && (hasNext || status === "error") && (
        <button type="button" className={`btn btn-secondary btn-sm ${styles.more}`} onClick={loadMore}>
          {status === "error" ? "다시 시도" : "댓글 더 보기"}
        </button>
      )}
      {toast}
    </>
  );
}

function failure(error: unknown): "error" | "gone" {
  return error instanceof ApiError && error.status === 404 ? "gone" : "error";
}

/** 댓글이나 대댓글 하나를 바꾼다 */
function update(comments: MemeComment[], id: number, change: (comment: MemeComment) => MemeComment): MemeComment[] {
  return comments.map((comment) =>
    comment.id === id ? change(comment) : { ...comment, replies: update(comment.replies, id, change) },
  );
}

/** 지운 뒤의 목록. 서버와 같은 규칙이다: 대댓글이 남은 댓글은 "삭제된 댓글"로 남고, 마지막 대댓글까지 지우면 함께 사라진다 */
function withoutComment(comments: MemeComment[], id: number): MemeComment[] {
  return comments
    .map((comment) => ({
      ...comment,
      deleted: comment.deleted || comment.id === id,
      replies: comment.replies.filter((reply) => reply.id !== id),
    }))
    .filter((comment) => !comment.deleted || comment.replies.length > 0);
}

/** 댓글 하나에 쓰는 동작들. 댓글과 대댓글이 같이 쓴다 */
type CommentActions = {
  onLike: (comment: MemeComment) => void;
  onEdit: (comment: MemeComment, content: string) => Promise<void>;
  onDelete: (comment: MemeComment) => void;
};

function CommentItem({
  comment,
  actions,
  onReply,
}: {
  comment: MemeComment;
  actions: CommentActions;
  onReply: (content: string) => Promise<void>;
}) {
  const [replying, setReplying] = useState(false);

  return (
    <li className={styles.comment}>
      <CommentBody comment={comment} actions={actions}>
        <span className={styles.replyCount}>
          <Icon name="comment" size={14} strokeWidth={2} />
          <span className="sr-only">대댓글 </span>
          <span className="num">{comment.replies.length}</span>
        </span>
        <button type="button" className="action" aria-expanded={replying} onClick={() => setReplying((open) => !open)}>
          {replying ? "대댓글 취소" : "대댓글 작성"}
        </button>
      </CommentBody>

      {replying && !comment.deleted && (
        <div className={styles.replyForm}>
          <CommentForm
            label="대댓글"
            placeholder="대댓글을 입력하세요"
            onSubmit={async (content) => {
              await onReply(content);
              setReplying(false);
            }}
          />
        </div>
      )}

      {comment.replies.length > 0 && (
        <ul className={`panel ${styles.replies}`}>
          {comment.replies.map((reply) => (
            <li key={reply.id} className={styles.reply}>
              <Icon name="reply" size={16} className={styles.replyIcon} />
              <CommentBody comment={reply} actions={actions} />
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

/** 댓글의 내용과 동작 줄. 내 댓글에는 수정·삭제, 다른 사람 댓글에는 신고를 둔다 */
function CommentBody({
  comment,
  actions,
  children,
}: {
  comment: MemeComment;
  actions: CommentActions;
  /** 공감 뒤에 붙일 내용(대댓글 수, 대댓글 버튼) */
  children?: ReactNode;
}) {
  const [editing, setEditing] = useState(false);

  if (comment.deleted) {
    return <p className={styles.commentDeleted}>삭제된 댓글입니다.</p>;
  }
  const author = comment.authorNickname ?? "";
  return (
    <div className={styles.commentBody}>
      <span className="avatar avatar-sm" aria-hidden="true">
        {author.slice(0, 1)}
      </span>
      <div className={styles.commentText}>
        <p className={styles.commentMeta}>
          <span className={styles.commentAuthor}>{author}</span>
          <time className="num" dateTime={comment.createdAt}>
            {formatDateTime(comment.createdAt)}
          </time>
          {comment.updatedAt !== comment.createdAt && "(수정됨)"}
        </p>
        {editing ? (
          <CommentForm
            label="댓글 수정"
            submitLabel="저장"
            initialContent={comment.content ?? ""}
            onCancel={() => setEditing(false)}
            onSubmit={async (content) => {
              await actions.onEdit(comment, content);
              setEditing(false);
            }}
          />
        ) : (
          <>
            <p className={styles.commentContent}>{comment.content}</p>
            <div className={styles.commentActions}>
              <button
                type="button"
                className="action"
                aria-pressed={comment.likedByMe}
                onClick={() => actions.onLike(comment)}
              >
                <Icon name="heart" size={14} strokeWidth={2} />
                <span className="sr-only">공감 </span>
                <span className="num">{comment.likeCount}</span>
              </button>
              {children}
              {comment.mine ? (
                <>
                  <button type="button" className="action" onClick={() => setEditing(true)}>
                    수정
                  </button>
                  <button type="button" className="action" onClick={() => actions.onDelete(comment)}>
                    삭제
                  </button>
                </>
              ) : (
                <ReportButton
                  className="action"
                  reported={comment.accusedByMe}
                  target={{ label: `${author} 님의 댓글`, path: `/api/lookup/comments/${comment.id}/accuses` }}
                />
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}

/** 댓글·대댓글 쓰기와 수정. 실패하면 쓴 글을 두고 아래에 이유를 보인다 */
function CommentForm({
  label,
  placeholder,
  submitLabel = "전송",
  initialContent = "",
  onSubmit,
  onCancel,
}: {
  label: string;
  placeholder?: string;
  submitLabel?: string;
  initialContent?: string;
  onSubmit: (content: string) => Promise<void>;
  onCancel?: () => void;
}) {
  const [content, setContent] = useState(initialContent);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!content.trim() || submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit(content.trim());
      setContent(initialContent);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught.fieldMessage("content") ?? caught.message);
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form onSubmit={submit} className={styles.commentForm}>
      <textarea
        className="textarea"
        aria-label={label}
        placeholder={placeholder}
        value={content}
        maxLength={MAX_LENGTH}
        aria-invalid={error ? true : undefined}
        onChange={(event) => setContent(event.target.value)}
      />
      <div className={styles.commentFormFoot}>
        {error && (
          <span role="alert" className="field-error">
            {error}
          </span>
        )}
        {onCancel && (
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>
            취소
          </button>
        )}
        <button type="submit" className="btn btn-primary btn-sm" disabled={submitting || !content.trim()}>
          {submitLabel}
        </button>
      </div>
    </form>
  );
}
