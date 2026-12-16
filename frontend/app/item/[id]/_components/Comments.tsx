"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from "react";
import styles from "@/app/item/[id]/_components/Comments.module.css";
import { formatDate } from "@/app/item/_lib/format";
import {
  ITEM_COMMENT_TARGET_EVENT,
  ITEM_COMMENTS_REFRESH_EVENT,
  type ItemComment,
  type ItemCommentSort,
  type ItemCommentTarget,
} from "@/app/item/_lib/types";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import LoginPrompt from "@/components/LoginPrompt";
import ReportModal from "@/components/ReportModal";
import BlockConfirm from "@/app/item/_components/BlockConfirm";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";
import { useScrollToHash } from "@/lib/useScrollToHash";

type CommentsProps = {
  questionId: number;
  commentCount: number;
  /** 서버에서 받은 첫 페이지(최신 댓글) */
  initialPage: PageResponse<ItemComment>;
  pageSize: number;
  /** 서버가 로그인 없이 그렸는지(renderedAsGuest). 그렇다면 댓글·답글 입력칸 대신 로그인 안내를 보인다 */
  asGuest: boolean;
};

// 댓글 목록(최신순·공감순, 대댓글은 오래된 순)과 작성·답글·공감.
// 첫 페이지는 서버에서 받고, "더 보기"와 작성 후 새로 고침은 apiFetch로 직접 부른다.
// 로그인하지 않았으면(asGuest) 댓글·답글 입력칸 대신 로그인 안내를 보인다. 공감·신고·차단은 누르면 apiFetch가 로그인 화면으로 보낸다.
// 댓글·답글마다 "신고"를 두고, 신고 모달(components/ReportModal.tsx) 하나를 같이 쓴다. 내 댓글에는 신고 대신 수정·삭제가 있다.
// 수정은 그 자리에서 입력칸으로 바뀌고, 삭제는 확인 뒤 목록을 다시 받는다(답글이 남은 댓글은 "삭제된 댓글입니다"로 남는다).
// 이미 신고한 댓글(서버의 accusedByMe, 또는 이 화면에서 접수함)은 누를 수 없는 "신고함"으로 보인다.
export default function Comments({
  questionId,
  commentCount,
  initialPage,
  pageSize,
  asGuest,
}: CommentsProps) {
  const router = useRouter();
  // 로그인 뒤 "#comments"로 돌아오면 댓글 칸으로 옮긴다(LoginPrompt anchor)
  useScrollToHash("comments");
  const [comments, setComments] = useState(initialPage.content);
  const [page, setPage] = useState(initialPage.page);
  const [hasNext, setHasNext] = useState(initialPage.hasNext);
  const [loadingMore, setLoadingMore] = useState(false);
  const [sort, setSort] = useState<ItemCommentSort>("latest");
  /** 신고 모달을 연 댓글. null이면 닫혀 있다. 모달에 넘길 대상도 여기서 만든다 */
  const [reporting, setReporting] = useState<ItemComment | null>(null);
  /** 작성자 차단 확인 팝업을 연 댓글. null이면 닫혀 있다 */
  const [blocking, setBlocking] = useState<ItemComment | null>(null);
  /** 이 화면에서 신고를 접수한(또는 이미 신고했다고 들은) 댓글 id */
  const [reportedIds, setReportedIds] = useState<ReadonlySet<number>>(() => new Set());
  const [toast, showToast] = useBToast();
  /** 추천 아이템 카드에서 [댓글 달기]를 누르면 이 입력칸이 그 아이템 댓글이 된다. 없으면 질문 글 댓글 */
  const [target, setTarget] = useState<ItemCommentTarget | null>(null);

  useEffect(() => {
    function onTarget(event: Event) {
      const detail = (event as CustomEvent<ItemCommentTarget>).detail;
      if (!detail || typeof detail.itemId !== "number" || typeof detail.itemTitle !== "string") {
        return;
      }
      setTarget(detail);
    }
    window.addEventListener(ITEM_COMMENT_TARGET_EVENT, onTarget);
    return () => window.removeEventListener(ITEM_COMMENT_TARGET_EVENT, onTarget);
  }, []);

  function markReported(message: string) {
    if (reporting) {
      setReportedIds((current) => new Set(current).add(reporting.id));
    }
    showToast(message);
  }

  function isReported(comment: ItemComment) {
    return comment.accusedByMe || reportedIds.has(comment.id);
  }

  const fetchPage = useCallback((nextSort: ItemCommentSort, nextPage: number) => {
    return apiFetch<PageResponse<ItemComment>>(
      `/api/items/${questionId}/comments?sort=${nextSort}&page=${nextPage}&size=${pageSize}`,
      { redirectOnUnauthorized: false },
    );
  }, [questionId, pageSize]);

  /** 정렬을 바꾸거나 새로 고칠 때 첫 페이지부터 다시 받는다 */
  const loadFirst = useCallback(async (nextSort: ItemCommentSort) => {
    const first = await fetchPage(nextSort, 0);
    setSort(nextSort);
    setComments(first.content);
    setPage(first.page);
    setHasNext(first.hasNext);
  }, [fetchPage]);

  useEffect(() => {
    function onRefresh() {
      // 추천 아이템을 열면 새로 보이는 댓글을 다시 받는다. 실패해도 화면의 다른 동작은 남긴다
      loadFirst(sort).catch(() => {});
    }
    window.addEventListener(ITEM_COMMENTS_REFRESH_EVENT, onRefresh);
    return () => window.removeEventListener(ITEM_COMMENTS_REFRESH_EVENT, onRefresh);
  }, [loadFirst, sort]);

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

  /** 내 댓글 수정. 실패하면 입력칸에 오류를 보이도록 그대로 던진다 */
  async function editComment(target: ItemComment, content: string) {
    const updated = await apiFetch<ItemComment>(`/api/items/comments/${target.id}`, {
      method: "PATCH",
      body: { content },
    });
    setComments((current) => current.map((comment) => applyEdit(comment, updated)));
  }

  /** 내 댓글 삭제. 답글이 남은 댓글은 "삭제된 댓글"로 바뀌므로 목록과 위쪽 댓글 수를 다시 받는다 */
  async function deleteComment(target: ItemComment) {
    if (!window.confirm("댓글을 삭제할까요?")) {
      return;
    }
    try {
      await apiFetch(`/api/items/comments/${target.id}`, { method: "DELETE" });
      await loadFirst(sort);
      router.refresh();
      showToast("댓글을 삭제했어요");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        showToast(caught.message);
      }
    }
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

      {/* 로그인하지 않았으면 다 쓴 뒤 로그인 화면으로 넘어가며 쓴 내용이 사라지므로, 입력칸 대신 로그인을 권한다 */}
      {asGuest ? (
        <LoginPrompt message="로그인하면 댓글을 남길 수 있어요." anchor="comments" />
      ) : (
        <CommentForm
          questionId={questionId}
          placeholder="궁금한 점이나 의견을 남겨 주세요"
          itemId={target?.itemId}
          inputId="item-comment-input"
          target={target}
          onClearTarget={() => setTarget(null)}
          onDone={async () => {
            setTarget(null);
            await reload();
          }}
        />
      )}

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
              onReport={setReporting}
              onBlock={setBlocking}
              isReported={isReported}
              onEdit={editComment}
              onDelete={deleteComment}
              onReplied={reload}
              asGuest={asGuest}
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

      <BlockConfirm
        target={
          blocking && {
            nickname: blocking.authorNickname ?? "",
            path: `/api/items/comments/${blocking.id}/block-author`,
          }
        }
        onClose={() => setBlocking(null)}
        onDone={() => {
          showToast(`${blocking?.authorNickname ?? ""} 님을 차단했어요`);
          // 보던 정렬 그대로 다시 받는다. 실패해도 처리되지 않은 오류로 남기지 않는다(삭제 처리와 같다)
          loadFirst(sort)
            .catch(() => {})
            .then(() => router.refresh());
        }}
      />
      <ReportModal
        target={
          reporting && {
            label: `${reporting.authorNickname} 님의 댓글`,
            path: `/api/items/comments/${reporting.id}/accuses`,
          }
        }
        onClose={() => setReporting(null)}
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

function applyEdit(comment: ItemComment, updated: ItemComment): ItemComment {
  if (comment.id === updated.id) {
    return { ...comment, content: updated.content, updatedAt: updated.updatedAt };
  }
  return { ...comment, replies: comment.replies.map((reply) => applyEdit(reply, updated)) };
}

/** 댓글 하나에 쓰는 동작들. 댓글과 답글이 같이 쓴다 */
type CommentActions = {
  onLike: (comment: ItemComment) => void;
  onReport: (comment: ItemComment) => void;
  onBlock: (comment: ItemComment) => void;
  isReported: (comment: ItemComment) => boolean;
  onEdit: (comment: ItemComment, content: string) => Promise<void>;
  onDelete: (comment: ItemComment) => void;
};

function CommentItem({
  questionId,
  comment,
  onReplied,
  asGuest,
  ...actions
}: CommentActions & {
  questionId: number;
  comment: ItemComment;
  onReplied: () => Promise<void>;
  asGuest: boolean;
}) {
  const [replying, setReplying] = useState(false);

  return (
    <li className="b-cm">
      <CommentEntry
        comment={comment}
        {...actions}
        replyToggle={
          <button type="button" onClick={() => setReplying((open) => !open)} aria-expanded={replying}>
            {replying ? "답글 취소" : "답글 달기"}
          </button>
        }
      />

      {replying && asGuest && (
        <div className={styles.replyForm}>
          <LoginPrompt message="로그인하면 답글을 남길 수 있어요." anchor="comments" />
        </div>
      )}
      {replying && !asGuest && (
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
              <CommentEntry comment={reply} {...actions} />
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

/**
 * 댓글 하나의 내용과 동작 줄. 삭제된 댓글은 안내 문구만, 수정 중이면 입력칸을 보인다.
 * 내 댓글에는 수정·삭제, 다른 사람 댓글에는 신고를 둔다. replyToggle은 댓글(답글 아님)에만 넘긴다
 */
function CommentEntry({
  comment,
  onLike,
  onReport,
  onBlock,
  isReported,
  onEdit,
  onDelete,
  replyToggle,
}: CommentActions & { comment: ItemComment; replyToggle?: ReactNode }) {
  const [editing, setEditing] = useState(false);

  if (comment.deleted) {
    return <p className={styles.notice}>삭제된 댓글입니다</p>;
  }
  if (comment.blocked) {
    return <p className={styles.notice}>차단한 회원의 댓글이에요</p>;
  }
  if (editing) {
    return (
      <EditForm
        initialContent={comment.content ?? ""}
        onCancel={() => setEditing(false)}
        onSave={async (content) => {
          await onEdit(comment, content);
          setEditing(false);
        }}
      />
    );
  }
  return (
    <>
      <CommentBody comment={comment} />
      <div className="b-cm-m">
        <LikeButton comment={comment} onLike={onLike} />
        {replyToggle}
        {comment.mine ? (
          <>
            <button type="button" onClick={() => setEditing(true)}>
              수정
            </button>
            <button type="button" onClick={() => onDelete(comment)}>
              삭제
            </button>
          </>
        ) : (
          <>
            <button type="button" onClick={() => onBlock(comment)}>
              차단
            </button>
            <ReportAction comment={comment} reported={isReported(comment)} onReport={onReport} />
          </>
        )}
      </div>
    </>
  );
}

function CommentBody({ comment }: { comment: ItemComment }) {
  return (
    <>
      <p className="b-cm-w">
        <span>{comment.authorNickname}</span>
        <time className="b-mut num">
          {formatDate(comment.createdAt)}
          {comment.updatedAt !== comment.createdAt && " (수정됨)"}
        </time>
      </p>
      <p className={`b-cm-body ${styles.body}`}>
        {comment.itemTitle && <span className={`b-tag ${styles.itemTag}`}>{comment.itemTitle}</span>}
        <span className={styles.bodyText}>{comment.content}</span>
      </p>
    </>
  );
}

/** 내 댓글 수정 입력칸. 저장에 실패하면 서버 문구를 아래에 보인다 */
function EditForm({
  initialContent,
  onCancel,
  onSave,
}: {
  initialContent: string;
  onCancel: () => void;
  onSave: (content: string) => Promise<void>;
}) {
  const [content, setContent] = useState(initialContent);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const written = content.trim();
    if (!written) {
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await onSave(written);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught.fieldMessage("content") ?? caught.message);
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} className={styles.form}>
      <div className="b-cbox">
        <input
          type="text"
          value={content}
          onChange={(event) => setContent(event.target.value)}
          maxLength={500}
          aria-label="댓글 수정"
          aria-invalid={error ? true : undefined}
          className={`b-input ${styles.input}`}
          autoFocus
        />
        <button type="button" onClick={onCancel} className="b-btn b-btn-sec">
          취소
        </button>
        <button type="submit" disabled={saving || !content.trim()} className="b-btn b-btn-pri">
          저장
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
  itemId,
  inputId,
  target,
  onClearTarget,
}: {
  questionId: number;
  parentId?: number;
  placeholder: string;
  onDone: () => Promise<void>;
  /** 추천 아이템 댓글이면 그 아이템. 답글은 부모가 아이템을 정하므로 보내지 않는다 */
  itemId?: number;
  inputId?: string;
  /** 입력칸 위에 붙는 대상 알약. 질문 글 댓글이면 없다 */
  target?: ItemCommentTarget | null;
  onClearTarget?: () => void;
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
        body: { parentId: parentId ?? null, itemId: itemId ?? null, content: content.trim() },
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
      {target && (
        <p className={styles.target}>
          <span className={`b-tag ${styles.targetTag}`}>
            {target.itemTitle}
            <button type="button" className={styles.dismiss} onClick={onClearTarget} aria-label="댓글 대상 해제">
              <Icon name="close" size={12} />
            </button>
          </span>
        </p>
      )}
      <div className="b-cbox">
        {/* 한 줄 입력이라 Enter로 바로 등록된다 */}
        <input
          id={inputId}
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
