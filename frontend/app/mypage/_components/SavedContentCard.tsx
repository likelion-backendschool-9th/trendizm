import Image from "next/image";
import Link from "next/link";
import styles from "@/app/mypage/_components/SavedContentCard.module.css";
import Icon from "@/components/Icon";

export type SavedContent =
  | {
      type: "trend";
      id: number;
      category: string;
      title: string;
      summary: string;
      commentCount: number;
      // 추천받은 상품 중 등록된 순으로 첫 번째. image는 public 폴더 기준 경로
      recommendedItem: { image?: string; name: string; price: string };
    }
  | {
      type: "rating";
      id: number;
      title: string;
      meta: string;
      likeRatio: number;
      dislikeRatio: number;
    };

// 저장한 콘텐츠 카드. 마이페이지와 저장한 콘텐츠 화면에서 함께 쓴다.
// 테두리 없이 한 줄로 그린다. 묶는 쪽(.card + .list-divided)이 테두리와 사이 가로선을 준다.
export default function SavedContentCard({ content }: { content: SavedContent }) {
  if (content.type === "trend") {
    return (
      <article className={styles.row}>
        <div className={styles.body}>
          <p className={styles.kind}>
            <Icon name="item" size={14} strokeWidth={2} />
            트렌드 아이템
          </p>
          <h3 className={styles.title}>
            <span className="badge badge-outline">{content.category}</span>
            <Link href={`/item/${content.id}`}>{content.title}</Link>
          </h3>
          <p className={`clamp-2 ${styles.summary}`}>{content.summary}</p>
          <p className={styles.comments}>
            <Icon name="comment" size={14} strokeWidth={2} />
            댓글 {content.commentCount}개
          </p>
        </div>

        <div className={`panel ${styles.product}`}>
          {content.recommendedItem.image ? (
            // 상자(.thumb)가 정사각형 자리를 잡고, 그림은 그 안을 채운다(넘치는 위아래는 잘린다).
            <span className={`thumb ratio-1x1 ${styles.productThumb}`}>
              <Image
                src={content.recommendedItem.image}
                alt={content.recommendedItem.name}
                fill
                sizes="72px"
              />
            </span>
          ) : (
            <span aria-hidden className={`thumb ratio-1x1 ${styles.productThumb}`}>
              <Icon name="image" />
            </span>
          )}
          <div className={styles.productInfo}>
            <p className={styles.productCaption}>추천받은 상품 1 (등록된 순)</p>
            <dl className={styles.productSpec}>
              <dt>이름</dt>
              <dd className="truncate">{content.recommendedItem.name}</dd>
              <dt>가격</dt>
              <dd className={`num ${styles.price}`}>{content.recommendedItem.price}</dd>
            </dl>
          </div>
        </div>
      </article>
    );
  }

  return (
    <article className={styles.row}>
      <span aria-hidden className={`thumb ratio-3x4 ${styles.poster}`}>
        <Icon name="image" />
      </span>
      <div className={styles.body}>
        <p className={styles.kind}>
          <Icon name="rating" size={14} strokeWidth={2} />
          컨텐츠 별 호/불호 평점
        </p>
        <h3 className={styles.title}>
          {/* 호/불호 공통 상세 페이지가 없어 좋아요 상세로 보낸다. */}
          <Link href={`/rating/${content.id}/like`}>{content.title}</Link>
        </h3>
        <p className={styles.meta}>{content.meta}</p>
        <div className={styles.ratio}>
          {/* 채운 쪽이 좋아요, 남은 쪽이 싫어요다. 비율은 아래 글자로도 적는다. */}
          <div aria-hidden className="meter">
            <span className="meter-fill" style={{ width: `${content.likeRatio}%` }} />
          </div>
          <p className={`num ${styles.ratioLabels}`}>
            <span>좋아요 {content.likeRatio}%</span>
            <span>싫어요 {content.dislikeRatio}%</span>
          </p>
        </div>
      </div>
    </article>
  );
}
