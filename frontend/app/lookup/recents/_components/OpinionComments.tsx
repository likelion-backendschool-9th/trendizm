"use client";

import { useState } from "react";
import { formatDateTime } from "@/app/lookup/_lib/format";
import type { MemeComment } from "@/app/lookup/_lib/types";
import styles from "@/app/lookup/recents/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";

// "가장 많이 동의한 의견"의 댓글. 처음 펼칠 때 불러온다. 대댓글은 표시하지 않는다.

const PAGE_SIZE = 10;

export default function OpinionComments({ opinionId, count }: { opinionId: number; count: number }) {
  const [comments, setComments] = useState<MemeComment[]>([]);
  /** 다음에 불러올 페이지(0부터). 다 불러왔으면 null */
  const [nextPage, setNextPage] = useState<number | null>(0);
  /** gone: 목록을 연 뒤 의견이나 문서가 숨겨졌다. 다시 시도해도 받을 수 없다 */
  const [status, setStatus] = useState<"idle" | "loading" | "error" | "gone">("idle");

  async function load() {
    if (nextPage === null || status === "loading" || status === "gone") return;
    setStatus("loading");
    try {
      const page = await apiFetch<PageResponse<MemeComment>>(
        `/api/lookup/interpretations/${opinionId}/comments?page=${nextPage}&size=${PAGE_SIZE}`,
        { redirectOnUnauthorized: false },
      );
      // 그사이 새 댓글이 달리면 이미 받은 댓글이 다음 페이지에 다시 올 수 있다
      setComments((prev) => [...prev, ...page.content.filter((comment) => !prev.some((old) => old.id === comment.id))]);
      setNextPage(page.hasNext ? nextPage + 1 : null);
      setStatus("idle");
    } catch (error) {
      setStatus(error instanceof ApiError && error.status === 404 ? "gone" : "error");
    }
  }

  return (
    <details
      className={styles.comments}
      onToggle={(event) => {
        // 접었다 다시 펼칠 때는 받아 둔 댓글을 그대로 보인다
        if (event.currentTarget.open && comments.length === 0) {
          void load();
        }
      }}
    >
      <summary className="btn btn-soft btn-sm">
        <Icon name="comment" size={14} strokeWidth={2} />
        댓글 {count}개
        <Icon name="chevron-down" size={14} strokeWidth={2} className={styles.chevron} />
      </summary>
      <div className={`panel ${styles.commentPanel}`}>
        <p className={styles.commentHead}>
          이 의견에 달린 댓글
          <span className="badge badge-outline num">{count}</span>
        </p>
        {comments.length > 0 && (
          <ul className={styles.commentList}>
            {comments.map((comment) => (
              <li key={comment.id}>
                <p className={styles.commentMeta}>
                  {!comment.deleted && <span className={styles.commentAuthor}>{comment.authorNickname}</span>}
                  <time className="num" dateTime={comment.createdAt}>
                    {formatDateTime(comment.createdAt)}
                  </time>
                </p>
                <p className={styles.commentBody}>{comment.deleted ? "삭제된 댓글입니다." : comment.content}</p>
              </li>
            ))}
          </ul>
        )}
        {status === "loading" && <p className={styles.commentState}>불러오는 중...</p>}
        {status === "error" && (
          <p role="alert" className={styles.commentState}>
            댓글을 불러오지 못했어요.
          </p>
        )}
        {status === "gone" && (
          <p role="alert" className={styles.commentState}>
            지금은 볼 수 없는 의견이에요.
          </p>
        )}
        {status === "idle" && nextPage === null && comments.length === 0 && (
          <p className={styles.commentState}>아직 댓글이 없어요.</p>
        )}
        {(status === "idle" || status === "error") && nextPage !== null && (comments.length > 0 || status === "error") && (
          <button type="button" className={`btn btn-secondary btn-sm ${styles.more}`} onClick={load}>
            {status === "error" ? "다시 시도" : "댓글 더 보기"}
          </button>
        )}
      </div>
    </details>
  );
}
