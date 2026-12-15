// 관리자 회원 관리 API 응답. 백엔드 AdminMembersResponse, AdminMembersStatsResponse, AdminMemberSanctionsResponse, AdminMemberAccusesResponse와 같은 모양이다.

import type { AccuseType, ClosedAction } from "@/app/admin/accuses/_lib/types";
import type { PageResponse } from "@/lib/api/types";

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

/** 사유 하나의 최근 1년 위반 횟수와, 그 사유로 이번에 제한할 때 권장하는 기간(백엔드 SanctionReason 규칙) */
export type SanctionReasonCount = {
  reason: string;
  reasonLabel: string;
  /** 한 번으로도 피해가 큰 사유(선정적 게시물·개인정보 노출·사칭). 권장 기간이 7일부터 시작한다 */
  severe: boolean;
  /** 최근 1년 안에 시작된 제재 중 오처분 취소를 뺀 수(감경은 넣는다) */
  recentCount: number;
  /** 권장 기간 slug. PERIODS의 slug와 같다(예: "7d", "permanent") */
  recommendedPeriod: string;
};

/** GET /api/admin/members/{id}/sanctions. 최근 것부터 */
export type MemberSanctionHistory = {
  /** 오처분으로 취소한 것은 뺀 수(기간 제한 없이 전부) */
  violationCount: number;
  /** 그중 최근 1년 안에 시작된 수(사유 상관없이) */
  recentViolationCount: number;
  /** 모든 사유. SANCTION_REASONS와 같은 순서 */
  reasons: SanctionReasonCount[];
  sanctions: MemberSanction[];
};

/** 받은 신고 한 건(그 회원의 글이 신고된 것). 신고한 회원은 담지 않는다 */
export type AdminReceivedAccuse = {
  id: number;
  /** 신고된 글의 종류. 알 수 없는 대상이면 null */
  type: AccuseType | null;
  /** 신고 사유 slug(예: hate) */
  reason: string;
  /** open(처리 대기), 처리 결과, 또는 closed(처리 결과를 남기기 전에 닫힌 옛 신고) */
  status: "open" | "closed" | ClosedAction;
  /** 신고 당시 글 앞부분(200자, 넘으면 …). 남기지 않았으면 null */
  contentPreview: string | null;
  createdAt: string;
  /** 처리 대기면 null */
  closedAt: string | null;
};

/**
 * GET /api/admin/members/{id}/accuses?page=&size=. 요약은 단위가 둘이다.
 * total·open은 신고 건수(목록과 같은 단위), actioned·adMarked는 글 수(신고 30건이 달린 글을 한 번 숨기면 1)
 */
export type AdminReceivedAccuses = {
  total: number;
  /** 처리 대기 신고 건수 */
  open: number;
  /** 숨기거나 삭제한 글 수. 기각·단어 경고·광고 표시는 넣지 않는다 */
  actioned: number;
  /** 광고로 표시한 추천 아이템 수(뒷광고) */
  adMarked: number;
  /** 최신순 */
  accuses: PageResponse<AdminReceivedAccuse>;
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

/** GET /api/admin/members/{id}/activities/counts. 회원 목록의 작성 글·댓글·평점과 같은 기준이다 */
export type AdminMemberActivityCounts = {
  /** 밈 의견. 작성 글에 들어간다 */
  memeOpinion: number;
  /** 밈 댓글·대댓글. 댓글에 들어간다 */
  memeComment: number;
  /** 질문 글. 작성 글에 들어간다 */
  itemQuestion: number;
  /** 추천 아이템. 작성 글에 들어간다 */
  itemRecommendation: number;
  /** 아이템 댓글·대댓글. 댓글에 들어간다 */
  itemComment: number;
  /** 평점 후기 */
  ratingReview: number;
};

/** 활동 목록의 종류. GET .../activities?kind= 값과 같다 */
export type MemberActivityKind =
  | "meme-opinion"
  | "meme-comment"
  | "item-question"
  | "item-recommendation"
  | "item-comment"
  | "rating-review";

/**
 * 회원이 쓴 활동 한 줄. title은 댓글이면 null이다.
 * hidden은 그 글이 숨김인지다. 댓글은 숨김 상태가 없어 항상 false다.
 * openable은 그 글과 대상(밈 문서·질문 글·평점 콘텐츠)이 모두 사용자 화면에 보일 때만 true다.
 */
export type AdminMemberActivity = {
  kind: MemberActivityKind;
  id: number;
  createdAt: string;
  title: string | null;
  content: string;
  hidden: boolean;
  /** 밈 문서 id, 질문 글 id, 평점 콘텐츠 id */
  targetId: number;
  /** 밈 단어, 질문 제목, 평점 콘텐츠 제목 */
  targetName: string;
  openable: boolean;
  /** 평점 후기만 "like"·"dislike"(사용자 화면의 탭). 다른 종류는 null */
  sentiment: "like" | "dislike" | null;
};
