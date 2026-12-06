// 관리자 호불호 평점 관리 API 응답. 백엔드 admin.application.dto와 같은 모양이다.

/** GET /api/admin/ratings/contents 목록과 /ranking의 콘텐츠 하나 */
export type AdminRatingContent = {
  id: number;
  title: string;
  /** 대분류 slug. 예: media */
  category: string;
  categoryLabel: string;
  subcategoryLabel: string;
  /** 진행 상태 화면 이름. 예: 방영중 */
  statusLabel: string;
  visibility: "public" | "hidden";
  /** 공개 후기 중 좋아요·싫어요 수 */
  likeCount: number;
  dislikeCount: number;
  /** 좋아요 + 싫어요 */
  participantCount: number;
  /** 이 콘텐츠 후기에 걸린 처리 대기 신고 수. 콘텐츠 자체는 신고 대상이 아니다 */
  openAccuseCount: number;
  /** 콘텐츠를 등록한 시각 */
  createdAt: string;
};

/** 특성 한 줄. 그 항목에 답한 회원이 없으면 value는 null, count는 0 */
export type AdminRatingTrait = {
  /** 항목 이름. 예: ageGroup */
  attribute: string;
  /** 화면 이름. 예: 연령대 */
  label: string;
  value: string | null;
  count: number;
};

/**
 * GET /api/admin/ratings/contents/{id}/traits. like·dislike는 연령대·성별·MBTI·직업·취미 순서로 항목마다 한 줄.
 * likeCount·dislikeCount는 공개 후기 수(탈퇴 회원 포함)이고, 특성은 탈퇴하지 않고 그 항목에 답한 회원만 센다
 */
export type AdminRatingTraits = {
  contentId: number;
  likeCount: number;
  dislikeCount: number;
  like: AdminRatingTrait[];
  dislike: AdminRatingTrait[];
};

export const VISIBILITY_LABELS: Record<AdminRatingContent["visibility"], string> = {
  public: "공개",
  hidden: "숨김",
};
