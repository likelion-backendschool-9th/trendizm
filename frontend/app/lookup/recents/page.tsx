import Link from "next/link";
import { RECENT_DOCUMENTS as DOCUMENTS } from "@/app/lookup/_lib/recentSample";
import styles from "@/app/lookup/recents/page.module.css";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";

// 와이어프레임: 밈 검색 - 리스트

export default function LookupRecentsPage() {
  return (
    <main className="page container">
      <header className="page-head">
        <div>
          <h1 className="page-title">최근 등록된 문서</h1>
          <p className="page-desc">
            모든 사용자가 검색한 단어와 사이트, 함께 나눈 의견을 모았어요.
            <br />
            (의견 1개 이상인 문서만 등록됩니다.)
          </p>
        </div>
        {/* TODO: 사이트 필터 연결 */}
        <select className={`select select-sm ${styles.siteFilter}`} name="site" aria-label="사이트" defaultValue="all">
          <option value="all">전체 사이트</option>
        </select>
      </header>

      <section>
        <header className="section-head">
          <h2 className={styles.count}>
            최근 등록 문서 <span className="num">{DOCUMENTS.length}</span>개
          </h2>
          {/* TODO: 정렬 연결 */}
          <div className="segmented" role="group" aria-label="정렬">
            {["최근 등록순", "의견 많은순"].map((sort, index) => (
              <button key={sort} type="button" className="segment" aria-pressed={index === 0}>
                {sort}
              </button>
            ))}
          </div>
        </header>

        <div className={styles.list}>
          {DOCUMENTS.map((document) => (
            <article key={document.id} className={`card ${styles.doc}`}>
              <header className={styles.docHead}>
                <div className={styles.docTitle}>
                  <h3 className={styles.word}>
                    <Link href={`/lookup/${document.word}`}>{document.word}</Link>
                  </h3>
                  <p className={styles.site}>
                    <Icon name="globe" size={14} strokeWidth={2} />
                    <span className="truncate">{document.siteUrl}</span>
                  </p>
                </div>
                <p className="badge">
                  의견 {document.opinionCount}개
                </p>
              </header>

              <section aria-label="가장 많이 동의한 의견" className={styles.top}>
                <p className="badge badge-outline">가장 많이 동의한 의견</p>
                <p className={styles.topHead}>
                  <span className={styles.topTitle}>{document.topOpinion.title}</span>
                  <span className={styles.topMeta}>
                    {document.topOpinion.author} · <time className="num">{document.topOpinion.createdAt}</time>
                  </span>
                </p>
                <p className={styles.agree}>
                  <Icon name="thumb-up" size={14} strokeWidth={2} />
                  <span>
                    <b className="text-pink num">{document.topOpinion.agreeCount}</b>명이 동의
                  </span>
                </p>
                <ul aria-label="작성자가 남긴 인용 예문" className={`quote ${styles.quotes}`}>
                  {document.quotes.map((quote) => (
                    <li key={quote}>{quote}</li>
                  ))}
                </ul>
              </section>

              {/* 대댓글은 표시하지 않는다. */}
              <div className={styles.docFoot}>
                <details className={styles.comments}>
                  <summary className="btn btn-soft btn-sm">
                    <Icon name="comment" size={14} strokeWidth={2} />
                    댓글 {document.comments.length}개
                    <Icon name="chevron-down" size={14} strokeWidth={2} className={styles.chevron} />
                  </summary>
                  <div className={`panel ${styles.commentPanel}`}>
                    <p className={styles.commentHead}>
                      이 의견에 달린 댓글
                      <span className="badge badge-outline num">{document.comments.length}</span>
                    </p>
                    <ul className={styles.commentList}>
                      {document.comments.map((comment) => (
                        <li key={comment.id}>
                          <p className={styles.commentMeta}>
                            <span className={styles.commentAuthor}>{comment.author}</span>
                            <time className="num">{comment.createdAt}</time>
                          </p>
                          <p className={styles.commentBody}>{comment.body}</p>
                        </li>
                      ))}
                    </ul>
                  </div>
                </details>
                {/* 댓글을 펼쳐도 접기 버튼과 같은 줄에 있도록 오른쪽 위에 고정한다. */}
                <Link
                  href={`/lookup/${document.word}/${document.topOpinion.id}`}
                  className={`section-more ${styles.all}`}
                >
                  의견 전체 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
                </Link>
              </div>
            </article>
          ))}
        </div>
      </section>

      <p className={styles.range}>
        1–{DOCUMENTS.length} / {DOCUMENTS.length}개 항목
      </p>
      {/* TODO: 실제 현재 페이지와 전체 페이지 수 연결 */}
      <Pagination currentPage={1} totalPages={1} />
    </main>
  );
}
