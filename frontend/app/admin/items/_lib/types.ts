// 관리자 트렌드 아이템 관리 API 응답. 백엔드 admin.application.dto와 같은 모양이다.

/** GET /api/admin/items/questions 목록의 질문 글 하나 */
export type AdminItemQuestion = {
  id: number;
  title: string;
  /** 본문 앞 200자(넘으면 …) */
  contentPreview: string;
  /** 대분류 slug. 예: fashion */
  category: string;
  categoryLabel: string;
  subcategoryLabel: string;
  status: "public" | "hidden";
  /** 탈퇴했거나 없는 회원이면 "탈퇴한 회원" */
  authorNickname: string;
  /** 처리 대기 중인 신고 수 */
  openAccuseCount: number;
  /** 공개 추천 아이템 수 */
  recommendationCount: number;
  /** 지우지 않은 댓글 수(대댓글 포함) */
  commentCount: number;
  viewCount: number;
  createdAt: string;
};

/** GET /api/admin/items/stats */
export type AdminItemStats = {
  total: number;
  visible: number;
  hidden: number;
  /** 처리 대기 신고가 있는 질문 글 수 */
  accused: number;
};

/** 대분류. 백엔드 ItemCategory와 같은 순서·slug다 */
export const CATEGORIES = [
  { slug: "fashion", label: "패션" },
  { slug: "beauty", label: "뷰티" },
  { slug: "living", label: "리빙" },
  { slug: "hobby", label: "취미" },
  { slug: "digital", label: "디지털" },
  { slug: "finance", label: "재테크" },
] as const;

export const STATUS_LABELS: Record<AdminItemQuestion["status"], string> = {
  public: "게시 중",
  hidden: "숨김",
};
