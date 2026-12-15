// 호불호 평점 API 응답. 백엔드 rating.application.dto의 XxxResponse와 같은 모양이다.

/** slug는 주소와 요청에 쓰는 값, label은 화면 이름 */
export type RatingLabel = { slug: string; label: string };

/** 좋아요·싫어요 집계. 후기가 없으면 비율·평균은 null */
export type SentimentStats = {
  likeCount: number;
  dislikeCount: number;
  likeRatio: number | null;
  likeAverageScore: number | null;
  dislikeAverageScore: number | null;
};

/** GET /api/ratings 목록의 콘텐츠 하나 */
export type RatingContentSummary = {
  id: number;
  category: RatingLabel;
  subcategory: RatingLabel;
  status: RatingLabel;
  title: string;
  imageUrl: string | null;
  ageRating: number | null;
  releasedAt: string | null;
  stats: SentimentStats;
  /** 좋아요·싫어요 후기 중 공감 많은 순 최대 2개 (목록에서만 온다. mine·likedByMe는 항상 false) */
  likePreviews?: RatingReviewItem[];
  dislikePreviews?: RatingReviewItem[];
};

/** 콘텐츠 목록 정렬 (백엔드 RatingContentSort slug) */
export const CONTENT_SORTS = [
  { slug: "latest", name: "최신순" },
  { slug: "reviews", name: "리뷰순" },
  { slug: "likes", name: "좋아요 많은 순" },
  { slug: "dislikes", name: "싫어요 많은 순" },
  { slug: "score", name: "평점 순" },
] as const;
export type ContentSort = (typeof CONTENT_SORTS)[number]["slug"];

export function isContentSort(value: string | undefined): value is ContentSort {
  return CONTENT_SORTS.some((sort) => sort.slug === value);
}

/** GET /api/ratings/{id} 콘텐츠 상세. extra 키는 RatingContentExtraKey (season, episodeLength) */
export type RatingContentDetail = RatingContentSummary & {
  description: string | null;
  extra: Record<string, unknown> | null;
  createdAt: string;
};

/** 후기 하나. mine·likedByMe·accusedByMe는 로그인하지 않았으면 false */
export type RatingReviewItem = {
  id: number;
  contentId: number;
  sentiment: RatingLabel;
  score: number;
  title: string;
  body: string;
  progress: number | null;
  /** 작성자가 내용을 가릴 때 쓴 경고문. null이면 가리지 않는다. 본문도 함께 오고 가리는 건 화면이 한다 */
  warning: string | null;
  authorNickname: string;
  mine: boolean;
  likeCount: number;
  likedByMe: boolean;
  /** 보는 사람이 이 후기를 이미 신고했는지 (처리된 신고 포함) */
  accusedByMe: boolean;
  /** 관리자가 숨긴 후기인지. 목록에는 없고 내 후기 조회로만 온다. 수정할 수 없다 */
  hiddenByAdmin: boolean;
  createdAt: string;
  updatedAt: string;
};

/** POST /api/ratings/{id}/reviews 응답. 처음 쓰면 created: true, rewardPoint: 10 */
export type RatingReviewSaveResult = {
  review: RatingReviewItem;
  created: boolean;
  rewardPoint: number;
};

export type Sentiment = "like" | "dislike";

/**
 * GET /api/ratings/{id}/audience?sentiment= 좋아한(싫어한) 사람들의 공통 특성 TOP5.
 * participants가 minParticipants보다 적으면 enough: false이고 value가 모두 null이다.
 * traits는 항상 다섯 줄(연령대·성별·MBTI·직업·취미). 두 명 이상 고른 값이 없으면 그 줄의 value는 null
 */
export type RatingAudience = {
  participants: number;
  minParticipants: number;
  enough: boolean;
  traits: { code: string; label: string; value: string | null }[];
};

/** 후기 정렬 (백엔드 ReviewSort slug) */
export const REVIEW_SORTS = [
  { slug: "latest", name: "최신순" },
  { slug: "likes", name: "공감순" },
  { slug: "score-high", name: "별점 높은 순" },
  { slug: "score-low", name: "별점 낮은 순" },
] as const;
export type ReviewSort = (typeof REVIEW_SORTS)[number]["slug"];
