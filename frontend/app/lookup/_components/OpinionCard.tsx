import Link from "next/link";
import styles from "@/app/lookup/_components/OpinionCard.module.css";
import type { MemeOpinion } from "@/app/lookup/_lib/types";

type OpinionCardProps = {
  opinion: MemeOpinion;
  /** 작성자가 남긴 사용 예시. 아직 따로 저장하지 않아 넘기는 곳이 없고, 없으면 칸을 보이지 않는다 */
  examples?: string[];
  // 주면 뜻 제목이 의견 상세로 가는 링크가 된다.
  detailHref?: string;
};

// 밈 검색 - 결과의 의견 카드. 결과 화면과 의견 상세 화면에서 함께 쓴다.
// 뜻(제목) → 설명 → 사용 예시 순서로 놓는다.
// TODO(lookup): 동의/비동의, 댓글, 신고는 요청을 연결하는 PR에서 다시 넣는다(모양은 OpinionCard.module.css에 남아 있다).
//   신고 주소: 의견 /api/lookup/interpretations/{id}/accuses, 댓글·대댓글 /api/lookup/comments/{id}/accuses
export default function OpinionCard({ opinion, examples = [], detailHref }: OpinionCardProps) {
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
    </article>
  );
}
