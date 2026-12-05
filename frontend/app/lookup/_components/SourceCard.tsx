import Image from "next/image";
import DeleteMemeButton from "@/app/lookup/_components/DeleteMemeButton";
import styles from "@/app/lookup/_components/SourceCard.module.css";
import type { Meme } from "@/app/lookup/_lib/types";
import Icon from "@/components/Icon";
import ReportButton from "@/components/ReportButton";
import { thumbnailSrc } from "@/lib/lookupLinks";

// 밈 검색 - 결과·의견 상세의 "콘텐츠 정보": 단어가 나온 콘텐츠의 썸네일과 제목·주소·단어.
// 위에 썸네일, 아래에 정보를 놓는다. 넓은 화면에서는 화면 왼쪽 칸에 들어가 좁게 보인다(배치는 [slug]/page.module.css).

type SourceCardProps = {
  meme: Meme;
  /** 신고·삭제 버튼을 둘지. 의견 쓰기 화면에서는 두지 않는다 */
  showActions?: boolean;
};

export default function SourceCard({ meme, showActions = true }: SourceCardProps) {
  return (
    <section aria-label="콘텐츠 정보" className={`card ${styles.source}`}>
      {/* TODO: 부가 기능으로 들어온 경우 확대 화면에서 단어를 테두리로 강조 */}
      <div className={`thumb ratio-16x9 ${styles.screenshot}`}>
        {meme.thumbnail ? (
          // 백엔드가 저장해 둔 이미지를 그대로 보인다(Next 이미지 변환을 거치지 않는다)
          <Image src={thumbnailSrc(meme.thumbnail)} alt="" fill unoptimized />
        ) : (
          <>
            <Icon name="image" size={28} />
            <p>썸네일이 없어요</p>
          </>
        )}
      </div>
      <dl className={styles.info}>
        {meme.title && (
          <div>
            <dt>컨텐츠 제목</dt>
            <dd>{meme.title}</dd>
          </div>
        )}
        <div>
          <dt>사이트 주소</dt>
          {/* 출처는 포인트 색(파랑)으로 구분한다 */}
          <dd className="text-blue">
            <a href={meme.sourceUrl} target="_blank" rel="noopener noreferrer nofollow">
              {meme.sourceUrl.replace(/^https?:\/\//, "")}
            </a>
          </dd>
        </div>
        <div>
          <dt>확인이 필요한 단어</dt>
          <dd className="text-violet">{meme.word}</dd>
        </div>
      </dl>
      {/* 내가 만든 문서는 신고 대신 삭제할 수 있다 */}
      {showActions &&
        (meme.mine ? (
          <DeleteMemeButton memeId={meme.id} word={meme.word} className={`action ${styles.report}`} />
        ) : (
          <ReportButton
            className={`action ${styles.report}`}
            reported={meme.accusedByMe}
            target={{ label: `"${meme.word}" 문서`, path: `/api/lookup/memes/${meme.id}/accuses` }}
          >
            <Icon name="flag" size={16} /> 신고
          </ReportButton>
        ))}
    </section>
  );
}
