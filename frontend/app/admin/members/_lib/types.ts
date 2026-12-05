// 관리자 회원 관리 API 응답. 백엔드 AdminMemberSummary, MemberAdminStats, MemberSanctionHistory와 같은 모양이다.

/** GET /api/admin/members 목록의 회원 하나. 탈퇴한 회원은 나오지 않는다 */
export type AdminMember = {
  id: number;
  nickname: string;
  email: string;
  /** 관리자 계정인지. 관리자는 이용을 제한할 수 없다 */
  admin: boolean;
  /** 이용 제한 중인지 */
  suspended: boolean;
  /** 지금 걸려 있는 제재의 id. 제한 중이 아니면 null */
  sanctionId: number | null;
  createdAt: string;
  /** 밈 의견 + 질문 글 + 추천 아이템 */
  postCount: number;
  /** 밈 댓글 + 아이템 댓글 */
  commentCount: number;
  /** 평점 후기 */
  reviewCount: number;
};

/** GET /api/admin/members/stats */
export type AdminMemberStats = {
  total: number;
  active: number;
  suspended: number;
};

/** 제재 한 번. 기간이 끝나거나 일찍 풀어도 이력에 남는다 */
export type MemberSanction = {
  id: number;
  reasonLabel: string;
  /** 위반 내용. 쓰지 않았으면 null */
  detail: string | null;
  startedAt: string;
  /** 영구면 null */
  endsAt: string | null;
  /** 지금 이 제재로 제한 중인지 */
  active: boolean;
  /** 관리자가 일찍 풀었을 때만 있다. 기간이 끝나 저절로 풀렸으면 null */
  releasedAt: string | null;
  releaseTypeLabel: string | null;
};

/** GET /api/admin/members/{id}/sanctions. 최근 것부터 */
export type MemberSanctionHistory = {
  /** 오처분으로 취소한 것은 뺀 수 */
  violationCount: number;
  sanctions: MemberSanction[];
};

/** 이용 제한 기간. 백엔드 SanctionPeriod와 같다 */
export const PERIODS = [
  { slug: "1d", label: "1일" },
  { slug: "3d", label: "3일" },
  { slug: "7d", label: "7일" },
  { slug: "30d", label: "30일" },
  { slug: "permanent", label: "영구" },
];

/** 이용 제한 사유. 백엔드 SanctionReason과 같다 */
export const SANCTION_REASONS = [
  { slug: "abuse", label: "욕설·비방" },
  { slug: "hate", label: "혐오·비하" },
  { slug: "sexual", label: "선정적 게시물" },
  { slug: "spam", label: "광고·도배" },
  { slug: "false_info", label: "허위 정보 유포" },
  { slug: "privacy", label: "개인정보 노출" },
  { slug: "impersonation", label: "사칭" },
  { slug: "copyright", label: "저작권 침해" },
  { slug: "report_abuse", label: "허위 신고 남용" },
  { slug: "etc", label: "기타" },
];

/** 제한을 일찍 푸는 이유. 백엔드 SanctionReleaseType과 같다 */
export const RELEASE_TYPES = [
  { slug: "early", label: "감경 (위반 횟수에 남음)" },
  { slug: "canceled", label: "오처분 취소 (위반 횟수에서 빠짐)" },
];

/** 위반 내용 길이 */
export const MAX_DETAIL_LENGTH = 500;
