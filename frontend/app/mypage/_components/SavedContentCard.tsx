import Image from "next/image";
import Link from "next/link";
import styles from "@/app/mypage/_components/SavedContentCard.module.css";
import type { ItemQuestionSummary } from "@/app/item/_lib/types";
import type { RatingContentSummary } from "@/app/rating/_lib/types";
import Icon from "@/components/Icon";
import { lookupHref, thumbnailSrc } from "@/lib/lookupLinks";

/** 저장한 콘텐츠 종류 (백엔드 SaveTargetContent의 slug) */
export type SavedType = "item" | "rating" | "meme";

/** 백엔드 MemeCardResponse */
export type SavedMeme = {
  id: number;
  word: string;
  title: string | null;
  thumbnail: string | null;
  warned: boolean;
};

/**
 * GET /api/saves/me 목록의 한 줄(#229). type에 맞는 item·rating·meme 중 하나만 온다.
 * 대상이 숨겨졌거나 지워졌으면 available이 false이고 셋 다 null이다.
 */
export type SavedContent = {
  id: number;
  type: SavedType;
  targetId: number;
  savedAt: string;
  available: boolean;
  item: ItemQuestionSummary | null;
  rating: RatingContentSummary | null;
  meme: SavedMeme | null;
};

export const SAVED_TYPE_LABELS: Record<SavedType, string> = {
  item: "트렌드 아이템",
  rating: "호/불호 평점",
  meme: "밈",
};

const SAVED_TYPE_ICONS: Record<SavedType, "item" | "rating" | "search"> = {
  item: "item",
  rating: "rating",
  meme: "search",
};

type SavedContentCardProps = {
  content: SavedContent;
  /** 오른쪽 끝에 둘 것(저장 해제 버튼 등) */
  action?: React.ReactNode;
};

// 저장한 콘텐츠 카드. 저장한 콘텐츠 화면(SavedList)과 마이페이지 첫 화면(SavedPreview)에서 함께 쓴다.
// 테두리 없이 한 줄로 그린다. 묶는 쪽(.card + .list-divided)이 테두리와 사이 가로선을 준다.
// 트렌드 아이템의 추천 아이템은 열람(100P) 전에는 이름·가격이 가려져 있어서, 여기서도 개수만 보이고 글에서 열게 한다.
export default function SavedContentCard({ content, action }: SavedContentCardProps) {
  return (
    <article className={styles.row}>
      {renderBody(content)}
      {action && <div className={styles.action}>{action}</div>}
    </article>
  );
}

function Kind({ type }: { type: SavedType }) {
  return (
    <p className={styles.kind}>
      <Icon name={SAVED_TYPE_ICONS[type]} size={14} strokeWidth={2} />
      {SAVED_TYPE_LABELS[type]}
    </p>
  );
}

function renderBody(content: SavedContent) {
  if (content.item) {
    const item = content.item;
    return (
      <>
        <div className={styles.body}>
          <Kind type="item" />
          <h3 className={styles.title}>
            <span className="badge badge-outline">{item.subcategory.label}</span>
            <Link href={`/item/${item.id}`}>{item.title}</Link>
          </h3>
          <p className={`clamp-2 ${styles.summary}`}>{item.contentPreview}</p>
          <p className={styles.comments}>
            <Icon name="comment" size={14} strokeWidth={2} />
            댓글 {item.commentCount}개
          </p>
        </div>
        <div className={`panel ${styles.product}`}>
          <span aria-hidden className={`thumb ratio-1x1 ${styles.productThumb}`}>
            <Icon name="lock" />
          </span>
          <div className={styles.productInfo}>
            <p className={styles.productCaption}>추천 아이템 {item.recommendationCount}개</p>
            <p className={styles.productNote}>
              {item.recommendationCount > 0
                ? "이름·가격은 글에서 열어볼 수 있어요"
                : "아직 추천받은 아이템이 없어요"}
            </p>
          </div>
        </div>
      </>
    );
  }

  if (content.rating) {
    const rating = content.rating;
    const { likeRatio } = rating.stats;
    const meta = [rating.status.label, rating.releasedAt && `${rating.releasedAt.replaceAll("-", ".")} 공개`]
      .filter(Boolean)
      .join(" · ");
    return (
      <>
        <span aria-hidden className={`thumb ratio-3x4 ${styles.poster}`}>
          {rating.imageUrl ? (
            // 관리자가 등록한 외부 이미지 주소라 next/image의 허용 도메인을 쓸 수 없다(평점 화면의 RatingImage와 같다)
            // eslint-disable-next-line @next/next/no-img-element
            <img src={rating.imageUrl} alt="" />
          ) : (
            <Icon name="image" />
          )}
        </span>
        <div className={styles.body}>
          <Kind type="rating" />
          <h3 className={styles.title}>
            {/* 호/불호 공통 상세 페이지가 없어 좋아요 상세로 보낸다. */}
            <Link href={`/rating/${rating.id}/like`}>{rating.title}</Link>
          </h3>
          <p className={styles.meta}>{meta}</p>
          {likeRatio === null ? (
            <p className={styles.meta}>아직 평가가 없어요</p>
          ) : (
            <div className={styles.ratio}>
              {/* 채운 쪽이 좋아요, 남은 쪽이 싫어요다. 비율은 아래 글자로도 적는다. */}
              <div aria-hidden className="meter">
                <span className="meter-fill" style={{ width: `${likeRatio}%` }} />
              </div>
              <p className={`num ${styles.ratioLabels}`}>
                <span>좋아요 {likeRatio}%</span>
                <span>싫어요 {100 - likeRatio}%</span>
              </p>
            </div>
          )}
        </div>
      </>
    );
  }

  if (content.meme) {
    const meme = content.meme;
    return (
      <>
        <span aria-hidden className={`thumb ratio-16x9 ${styles.memeThumb}`}>
          {meme.thumbnail ? (
            // 사용자 출처에서 받아 둔 썸네일이라 크기 최적화 없이 그대로 쓴다(밈 검색 화면과 같다)
            <Image
              src={thumbnailSrc(meme.thumbnail)}
              alt=""
              fill
              unoptimized
              className={meme.warned ? styles.blurred : undefined}
            />
          ) : (
            <Icon name="image" size={20} />
          )}
        </span>
        <div className={styles.body}>
          <Kind type="meme" />
          <h3 className={styles.title}>
            <Link href={lookupHref(meme.word, { meme: meme.id })}>{meme.word}</Link>
            {meme.warned && <span className="badge badge-danger">주의</span>}
          </h3>
          {/* 경고 문서는 출처 제목에 문제 표현이 있을 수 있어 뺀다(최근 본 밈과 같다) */}
          {meme.title && !meme.warned && <p className={`truncate ${styles.summary}`}>{meme.title}</p>}
        </div>
      </>
    );
  }

  // 저장한 뒤 숨겨졌거나 지워진 글. 무엇이었는지는 알려 주지 않고, 해제만 할 수 있게 한다
  return (
    <div className={styles.body}>
      <Kind type={content.type} />
      <h3 className={`${styles.title} ${styles.unavailable}`}>볼 수 없는 글이에요</h3>
      <p className={styles.meta}>숨겨졌거나 지워진 글이에요. 저장을 해제하면 목록에서 빠져요.</p>
    </div>
  );
}
