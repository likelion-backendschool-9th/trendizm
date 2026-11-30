import Link from "next/link";
import type { ReactNode } from "react";
import styles from "@/app/lookup/_components/OpinionCard.module.css";
import Icon from "@/components/Icon";
import ReportButton from "@/components/ReportButton";

export type OpinionReply = {
  id: number;
  author: string;
  body: string;
  createdAt: string;
  likeCount: number;
};

export type OpinionComment = OpinionReply & {
  replies: OpinionReply[];
};

export type Opinion = {
  id: number;
  meaning: string;
  author: string;
  agreeCount: number;
  description: string;
  examples: string[];
  comments: OpinionComment[];
};

type OpinionCardProps = {
  opinion: Opinion;
  // 주면 뜻 제목이 의견 상세로 가는 링크가 된다.
  detailHref?: string;
};

// 밈 검색 - 결과의 의견 카드. 결과 화면과 의견 상세 화면에서 함께 쓴다.
// 뜻(제목) → 설명 → 사용 예시 → 동의/비동의 → 댓글 순서로 놓는다.
// 의견과 댓글·대댓글마다 "신고" 버튼이 있고, 누르면 신고 모달(components/ReportModal.tsx)이 열린다.
// TODO(lookup): 지금은 예시 데이터라 신고를 보내지 않는다(모달이 준비 중이라고 알린다). 의견·댓글을 API로 불러오면
//   target에 path를 넘긴다: 의견 /api/lookup/interpretations/{id}/accuses, 댓글·대댓글 /api/lookup/comments/{id}/accuses
export default function OpinionCard({ opinion, detailHref }: OpinionCardProps) {
  return (
    <article className={`card ${styles.card}`}>
      <header className={styles.head}>
        <div className={styles.headText}>
          <h3 className={styles.meaning}>
            {detailHref ? <Link href={detailHref}>{opinion.meaning}</Link> : opinion.meaning}
          </h3>
          <p className={styles.agree}>
            동의자 <b className="text-pink num">{opinion.agreeCount}</b>명
          </p>
        </div>
        <p className={styles.author}>
          <span className="avatar avatar-sm" aria-hidden="true">
            {opinion.author.slice(0, 1)}
          </span>
          {opinion.author}
        </p>
      </header>

      <p className={styles.description}>{opinion.description}</p>

      <ul aria-label="사용 예시" className={`quote ${styles.examples}`}>
        {opinion.examples.map((example) => (
          <li key={example}>{example}</li>
        ))}
      </ul>

      {/* TODO: 동의/비동의 요청 연결 */}
      <div className={styles.votes}>
        <button type="button" className="btn btn-secondary btn-sm">
          <Icon name="thumb-up" size={16} /> 동의
        </button>
        <button type="button" className="btn btn-secondary btn-sm">
          <Icon name="thumb-down" size={16} /> 비동의
        </button>
        <ReportButton className={`action ${styles.report}`} target={{ label: `${opinion.author} 님의 의견` }}>
          <Icon name="flag" size={16} /> 신고
        </ReportButton>
      </div>

      <section className={styles.comments}>
        <h4 className={styles.commentsTitle}>
          댓글
          {opinion.comments.length > 0 && <span className="section-count">{opinion.comments.length}</span>}
        </h4>

        {/* TODO: 댓글 작성 요청 연결 */}
        <form className={styles.commentForm}>
          <textarea className="textarea" name="comment" aria-label="댓글" placeholder="댓글을 입력하세요" />
          <button type="submit" className="btn btn-primary btn-sm">
            전송
          </button>
        </form>

        {opinion.comments.length > 0 && (
          <ul className={`list-divided ${styles.commentList}`}>
            {opinion.comments.map((comment) => (
              <li key={comment.id} className={styles.comment}>
                <CommentBody comment={comment}>
                  <span className={styles.replyCount}>
                    <Icon name="comment" size={14} strokeWidth={2} />
                    <span className="sr-only">대댓글 </span>
                    <span className="num">{comment.replies.length}</span>
                  </span>
                  {/* TODO: 대댓글 입력창 열기 */}
                  <button type="button" className="action">
                    대댓글 작성
                  </button>
                </CommentBody>

                {comment.replies.length > 0 && (
                  <ul className={`panel ${styles.replies}`}>
                    {comment.replies.map((reply) => (
                      <li key={reply.id} className={styles.reply}>
                        <Icon name="reply" size={16} className={styles.replyIcon} />
                        <CommentBody comment={reply} />
                      </li>
                    ))}
                  </ul>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </article>
  );
}

function CommentBody({
  comment,
  children,
}: {
  comment: OpinionReply;
  // 행동 줄 끝에 붙일 내용 (답글 수, 대댓글 버튼 등)
  children?: ReactNode;
}) {
  return (
    <div className={styles.commentBody}>
      <span className="avatar avatar-sm" aria-hidden="true">
        {comment.author.slice(0, 1)}
      </span>
      <div className={styles.commentText}>
        <p className={styles.commentMeta}>
          <span className={styles.commentAuthor}>{comment.author}</span>
          <time className="num">{comment.createdAt}</time>
        </p>
        <p className={styles.commentContent}>{comment.body}</p>
        <div className={styles.commentActions}>
          {/* TODO: 댓글 공감 요청 연결 */}
          <span className={styles.replyCount}>
            <Icon name="heart" size={14} strokeWidth={2} />
            <span className="sr-only">공감 </span>
            <span className="num">{comment.likeCount}</span>
          </span>
          {children}
          <ReportButton className="action" target={{ label: `${comment.author} 님의 댓글` }} />
        </div>
      </div>
    </div>
  );
}
