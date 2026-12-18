// 트렌드 아이템 API 응답. 백엔드 item.application.dto의 XxxResponse와 같은 모양이다.

/** 대분류·소분류. slug는 주소와 요청에 쓰는 값, label은 화면 이름 */
export type ItemCategoryInfo = { slug: string; label: string };

/** 질문 글 목록 정렬 (백엔드 ItemQuestionSort slug). 기본값 latest는 주소에 쓰지 않는다 */
export const ITEM_QUESTION_SORTS = [
  { slug: "latest", name: "최신순" },
  { slug: "oldest", name: "오래된 순" },
  { slug: "recommendations", name: "추천 아이템 많은 순" },
  { slug: "likes", name: "좋아요 순" },
] as const;
export type ItemQuestionSort = (typeof ITEM_QUESTION_SORTS)[number]["slug"];

export function isItemQuestionSort(value: string | undefined): value is ItemQuestionSort {
  return ITEM_QUESTION_SORTS.some((sort) => sort.slug === value);
}

/** GET /api/items 목록의 질문 글 하나 */
export type ItemQuestionSummary = {
  id: number;
  category: ItemCategoryInfo;
  subcategory: ItemCategoryInfo;
  title: string;
  contentPreview: string;
  authorNickname: string;
  commentCount: number;
  recommendationCount: number;
  createdAt: string;
  viewCount: number;
  /** 질문자가 해결 표시를 했는지 */
  solved: boolean;
  /** 추천 많은 순 추천 아이템 최대 5개. 항상 잠긴 미리보기라 아이템 정보는 없다 */
  topRecommendations: ItemPreview[];
};

/** 추천 아이템의 광고 표시 (백엔드 ItemAdDisclosure의 slug). admin-marked만 관리자가 붙이고 나머지는 추천한 사람이 고른다. 화면 이름은 _lib/adDisclosure.ts에 있다 */
export type ItemAdDisclosure =
  | "paid-ad"
  | "free-product"
  | "discount"
  | "affiliate"
  | "insider"
  | "none"
  | "admin-marked";

/** 목록의 추천 아이템 미리보기(캐러셀 카드) */
export type ItemPreview = {
  id: number;
  targetAgeGroup: string | null;
  targetGender: string | null;
  adDisclosures: ItemAdDisclosure[];
  likeCount: number;
};

/** 질문자가 찾는 조건(질문 등록 때 선택). 적지 않은 칸은 null */
export type ItemQuestionConditions = {
  style: string | null;
  color: string | null;
  feel: string | null;
  material: string | null;
};

/** GET /api/items/{id} 질문 글 상세 */
export type ItemQuestion = {
  id: number;
  category: ItemCategoryInfo;
  subcategory: ItemCategoryInfo;
  title: string;
  content: string;
  authorNickname: string;
  /** 보는 사람이 쓴 글인지 (로그인하지 않았으면 false) */
  mine: boolean;
  /** 보는 사람이 이 글을 이미 신고했는지 (처리된 신고 포함, 로그인하지 않았으면 false) */
  accusedByMe: boolean;
  commentCount: number;
  recommendationCount: number;
  createdAt: string;
  /** 조회수. 상세를 불러올 때마다 1 오른다 */
  viewCount: number;
  /** 질문자가 찾는 조건. 적지 않은 칸은 null */
  conditions: ItemQuestionConditions;
  /** 질문자가 해결 표시를 했는지 */
  solved: boolean;
  /** "좋아요" 수 */
  likeCount: number;
  /** 보는 사람이 "좋아요"를 눌렀는지 (로그인하지 않았으면 false) */
  likedByMe: boolean;
  /** 보는 사람이 이 글의 작성자를 차단했는지. 화면은 본문을 가리고 "그래도 보기"를 둔다 */
  authorBlocked: boolean;
};

/** GET /api/items/{id}/adjacent 이전/다음 글. previous는 먼저 올라온 글, next는 나중에 올라온 글 (없으면 null) */
export type ItemQuestionLink = { id: number; title: string };
export type ItemAdjacentQuestions = { previous: ItemQuestionLink | null; next: ItemQuestionLink | null };

/** 댓글 정렬 (백엔드 ItemCommentSort slug) */
export type ItemCommentSort = "latest" | "likes";

/** 카드의 [댓글 달기]가 댓글 입력칸에 대상을 넘길 때 쓴다 */
export const ITEM_COMMENT_TARGET_EVENT = "trendizm-item-comment-target";

/** 추천 아이템을 연 뒤 댓글 목록을 다시 받을 때 쓴다 */
export const ITEM_COMMENTS_REFRESH_EVENT = "trendizm-item-comments-refresh";

export type ItemCommentTarget = { itemId: number; itemTitle: string };

/** 댓글. 대댓글은 replies에 오래된 순으로 들어 있다 */
/**
 * 댓글 하나. deleted면 삭제된 댓글(살아 있는 답글이 있어 남긴 것)이라 content·authorNickname이 null이고 공감·mine은 0·false다.
 * updatedAt이 createdAt과 다르면 수정한 댓글이다.
 */
export type ItemComment = {
  id: number;
  parentId: number | null;
  /** 추천 아이템 댓글이면 그 아이템. 질문 글 댓글이면 null */
  itemId: number | null;
  /** 보이는 댓글에만 담기는 제품 이름. 질문 글 댓글이면 null */
  itemTitle: string | null;
  content: string | null;
  authorNickname: string | null;
  likeCount: number;
  likedByMe: boolean;
  /** 보는 사람이 쓴 댓글인지 (로그인하지 않았으면 false) */
  mine: boolean;
  /** 보는 사람이 이 댓글을 이미 신고했는지 (처리된 신고 포함) */
  accusedByMe: boolean;
  deleted: boolean;
  /** 보는 사람이 차단한 회원의 댓글이면 true. content·authorNickname이 null이다 */
  blocked: boolean;
  createdAt: string;
  updatedAt: string;
  replies: ItemComment[];
};

/**
 * 추천 아이템. 잠겨 있으면(locked) 이름·판매처·가격·태그·설명·이미지·링크가 null이다.
 * 내가 등록한 아이템과 이미 연 아이템은 열린 상태로 온다.
 */
export type ItemRecommendation = {
  id: number;
  questionId: number;
  authorNickname: string;
  mine: boolean;
  locked: boolean;
  title: string | null;
  seller: string | null;
  price: number | null;
  tags: string[] | null;
  description: string | null;
  imageUrl: string | null;
  linkUrl: string | null;
  targetAgeGroup: string | null;
  targetGender: string | null;
  /** 잠겨 있어도 보인다 */
  adDisclosures: ItemAdDisclosure[];
  unlockPrice: number;
  /** "추천해요" 수 (잠겨 있어도 보인다) */
  likeCount: number;
  /** 보는 사람이 "추천해요"를 눌렀는지 (로그인하지 않았으면 false) */
  likedByMe: boolean;
  /** 보는 사람이 이 아이템을 이미 신고했는지 (처리된 신고 포함) */
  accusedByMe: boolean;
  createdAt: string;
};
