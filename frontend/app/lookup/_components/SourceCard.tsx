import Image from "next/image";
import CopyTitleButton from "@/app/lookup/_components/CopyTitleButton";
import DeleteMemeButton from "@/app/lookup/_components/DeleteMemeButton";
import SourceAddress from "@/app/lookup/_components/SourceAddress";
import styles from "@/app/lookup/_components/SourceCard.module.css";
import type { Meme } from "@/app/lookup/_lib/types";
import Icon from "@/components/Icon";
import ReportButton from "@/components/ReportButton";
import SaveButton from "@/components/SaveButton";
import { thumbnailSrc } from "@/lib/lookupLinks";
import { platformOf } from "@/lib/platform";

// 밈 검색 - 결과·의견 상세의 "콘텐츠 정보": 단어가 나온 콘텐츠의 썸네일과 제목·출처·원문·단어.
// 위에 썸네일, 아래에 정보를 놓는다. 넓은 화면에서는 화면 왼쪽 칸에 들어가 좁게 보인다(배치는 [slug]/page.module.css).

type SourceCardProps = {
  meme: Meme;
  /** 저장·신고·삭제 버튼을 둘지. 의견 쓰기 화면에서는 두지 않는다 */
  showActions?: boolean;
  /** 보는 사람이 이 문서를 저장했는지(GET /api/lookup/memes/{id}/saved를 fetchAsViewer로 받은 값). 버튼을 둘 때만 쓴다 */
  saved?: boolean;
};

/** 게시판 이름과 https 주소가 있을 때만 게시판으로 본다. javascript: 같은 주소는 링크로 만들지 않는다 */
function sourceSubforumOf(meme: Meme): { name: string; url: string } | null {
  const name = meme.sourceSubforumName;
  const url = meme.sourceSubforumUrl;
  if (!name || !url?.startsWith("https://")) {
    return null;
  }
  return { name, url };
}

export default function SourceCard({ meme, showActions = true, saved }: SourceCardProps) {
  const platform = platformOf(meme.sourceUrl);
  const subforum = sourceSubforumOf(meme);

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
            <dd className={styles.titleRow}>
              <span className={styles.titleText}>{meme.title}</span>
              <CopyTitleButton title={meme.title} />
            </dd>
          </div>
        )}
        {platform && (
          <div>
            <dt>출처</dt>
            {/* 출처는 포인트 색(파랑)으로 구분한다 */}
            <dd className="text-blue">
              <a href={platform.home} target="_blank" rel="noopener noreferrer nofollow">
                {platform.label}
              </a>
              {subforum && (
                <>
                  {" › "}
                  <a href={subforum.url} target="_blank" rel="noopener noreferrer nofollow">
                    {subforum.name}
                  </a>
                </>
              )}
            </dd>
          </div>
        )}
        {/* 주소를 보이지 않는 사이트(lib/platform.ts의 hideAddress)는 출처 이름만 보인다 */}
        {!platform?.hideAddress && (
          <div>
            <dt>원문 주소</dt>
            {/* 출처는 포인트 색(파랑)으로 구분한다 */}
            <dd className="text-blue">
              {/* 기기에 맞는 주소로 보인다(PC·모바일) */}
              <SourceAddress url={meme.sourceUrl} mobileUrl={meme.sourceMobileUrl} link />
              {subforum && meme.title && (
                <p className={styles.hint}>원문이 열리지 않으면 게시판에서 제목으로 찾아보세요</p>
              )}
            </dd>
          </div>
        )}
        <div>
          <dt>확인이 필요한 단어</dt>
          <dd className="text-violet">{meme.word}</dd>
        </div>
      </dl>
      {showActions && (
        <div className={styles.actions}>
          {/* 저장 여부는 화면이 서버에서 받아 넘긴다(아이템·평점 상세와 같다, #229). 문서가 바뀌면 누른 상태를 버리게 key를 둔다 */}
          <SaveButton key={meme.id} path={`/api/lookup/memes/${meme.id}/saved`} saved={saved ?? false} className="action" />
          {/* 내가 만든 문서는 신고 대신 삭제할 수 있다 */}
          {meme.mine ? (
            <DeleteMemeButton memeId={meme.id} word={meme.word} className="action" />
          ) : (
            <ReportButton
              className="action"
              reported={meme.accusedByMe}
              target={{ label: `"${meme.word}" 문서`, path: `/api/lookup/memes/${meme.id}/accuses` }}
            >
              <Icon name="flag" size={16} /> 신고
            </ReportButton>
          )}
        </div>
      )}
    </section>
  );
}
