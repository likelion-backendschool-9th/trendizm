import Link from "next/link";
import { formatDateTime } from "@/app/lookup/_lib/format";
import OpinionComments from "@/app/lookup/recents/_components/OpinionComments";
import type { MemeSummary } from "@/app/lookup/recents/_lib/types";
import styles from "@/app/lookup/recents/page.module.css";
import Icon from "@/components/Icon";
import { lookupHref } from "@/lib/lookupLinks";
import { platformOf } from "@/lib/platform";

type DocumentCardProps = {
  document: MemeSummary;
};

// 최근 등록된 문서 한 장: 단어·출처 → 가장 많이 동의한 의견(뜻, 본문 두 줄, 동의 수, 예문) → 댓글 펼치기.
// 관리자가 경고한 단어(warned)는 "주의"를 붙이고 의견과 댓글을 보이지 않는다. 단어를 누르면 확인을 받은 뒤 볼 수 있다(WarningGate).
export default function DocumentCard({ document }: DocumentCardProps) {
  const href = lookupHref(document.word, { meme: document.id });
  const opinion = document.topOpinion;
  const platform = platformOf(document.sourceUrl);
  const subforumName =
    document.sourceSubforumName && document.sourceSubforumUrl?.startsWith("https://")
      ? document.sourceSubforumName
      : null;
  // 주소로 읽을 수 없으면 지금처럼 주소를 그대로 보인다. 게시판이 있으면 사이트 · 게시판
  const siteLabel = platform
    ? subforumName
      ? `${platform.label} · ${subforumName}`
      : platform.label
    : document.sourceUrl.replace(/^https?:\/\//, "");

  return (
    <article className={`card ${styles.doc}`}>
      <header className={styles.docHead}>
        <div className={styles.docTitle}>
          <h3 className={styles.word}>
            <Link href={href}>{document.word}</Link>
          </h3>
          <p className={styles.site}>
            <Icon name="globe" size={14} strokeWidth={2} />
            <span className="truncate">{siteLabel}</span>
          </p>
        </div>
        <div className={styles.badges}>
          {document.warned && <p className="badge badge-danger">주의</p>}
          <p className="badge">의견 {document.opinionCount}개</p>
        </div>
      </header>

      {document.warned ? (
        <p className={`${styles.top} ${styles.warned}`}>
          비윤리적인 내용이 포함되어 있는 단어라 의견을 가렸어요.
        </p>
      ) : (
        opinion && (
          <section aria-label="가장 많이 동의한 의견" className={styles.top}>
            <p className="badge badge-outline">가장 많이 동의한 의견</p>
            <p className={styles.topHead}>
              <span className={styles.topTitle}>{opinion.meaning}</span>
              <span className={styles.topMeta}>
                {opinion.authorNickname} ·{" "}
                <time className="num" dateTime={opinion.createdAt}>
                  {formatDateTime(opinion.createdAt)}
                </time>
              </span>
            </p>
            {/* 본문은 두 줄까지만 보이고 넘치면 말줄임한다. 전체는 의견 상세에서 본다 */}
            {opinion.content && <p className={styles.topBody}>{opinion.content}</p>}
            <p className={styles.agree}>
              <Icon name="thumb-up" size={14} strokeWidth={2} />
              <span>
                <b className="text-pink num">{opinion.agreeCount}</b>명이 동의
              </span>
            </p>
            {opinion.examples.length > 0 && (
              <ul aria-label="사용 예문" className={`quote ${styles.quotes}`}>
                {opinion.examples.map((example, index) => (
                  <li key={index}>{example}</li>
                ))}
              </ul>
            )}
          </section>
        )
      )}

      <div className={styles.docFoot}>
        {!document.warned && opinion && <OpinionComments key={opinion.id} opinionId={opinion.id} count={opinion.commentCount} />}
        {/* 댓글을 펼쳐도 접기 버튼과 같은 줄에 있도록 오른쪽 위에 고정한다. */}
        <Link href={href} className={`section-more ${styles.all}`}>
          의견 전체 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </div>
    </article>
  );
}
