import type { ItemAdDisclosure } from "@/app/item/_lib/types";

// 관리자 신고 내역 API 응답과 화면 이름표. 백엔드 admin.application.dto와 같은 모양이다.

/** 신고 대상 종류 (백엔드 AccuseTargetType slug) */
export type AccuseType =
  | "memes"
  | "meme-interpretations"
  | "meme-comments"
  | "item-questions"
  | "item-recommendations"
  | "item-comments"
  | "rating-reviews";

/** open: 처리 대기, closed: 처리됨 */
export type AccuseStatus = "open" | "closed";

/** 신고를 닫은 처리 (백엔드 AccuseCloseAction slug) */
export type CloseAction = "dismissed" | "hidden" | "warned" | "deleted" | "ad_marked";
/**
 * 닫힌 신고에 남는 처리. 관리자가 고르는 처리(CloseAction)에 신고 누적 자동 숨김(auto_hidden, #210)이 더해진다.
 * 자동 숨김은 관리자가 고르는 처리가 아니라서 처리 버튼(actions.ts)에는 없다
 */
export type ClosedAction = CloseAction | "auto_hidden";

/** GET /api/admin/accuses 목록의 대상 하나. 대상을 찾을 수 없으면 신고 정보 말고는 null이다 */
export type AccuseSummary = {
  type: AccuseType;
  typeLabel: string;
  targetId: number;
  /** 처리 대기면 대기 신고 수, 처리됨이면 처리된 신고 수 */
  count: number;
  /** 사유 slug별 건수 */
  reasonCounts: Record<string, number>;
  /** 처리 대기면 마지막 신고 시각, 처리됨이면 마지막 처리 시각 */
  lastAt: string;
  closeAction: ClosedAction | null;
  authorId: number | null;
  authorNickname: string | null;
  title: string | null;
  text: string | null;
  /** 대상의 지금 상태: public, hidden, warned, deleted, ad_marked, content_hidden */
  status: string | null;
  contextId: number | null;
  contextTitle: string | null;
  contextUrl: string | null;
  /** 아이템이 속한 질문 글이 숨김인지. 숨긴 글은 사용자 화면이 404다 */
  contextHidden: boolean;
  /** 후기·밈 의견·밈 댓글·아이템 댓글이 첫 대기 신고(처리됨이면 마지막 처리)보다 늦게 고쳐졌는지 */
  editedAfterAccuse: boolean;
  /** 평점 후기의 경고문(작성자가 본문을 가릴 때 쓴다) */
  warning: string | null;
  /** 추천 아이템에만 있다. 회원에게는 잠겨 있는 내용이다 */
  recommendation: AccuseRecommendation | null;
};

/** 추천 아이템이 광고인지 판단할 때 보는 내용 */
export type AccuseRecommendation = {
  seller: string | null;
  linkUrl: string | null;
  imageUrl: string | null;
  /** 작성자가 고른 광고 표시. 관리자가 광고로 표시했으면 admin-marked도 들어 있다 */
  adDisclosures: ItemAdDisclosure[];
};

/** GET /api/admin/accuses/{type}/{id} 신고 한 건 */
export type AccuseDetail = {
  id: number;
  reason: string;
  description: string | null;
  /** 신고 당시 대상의 글. 목록의 text와 같은 모양이다. 남기지 않았으면(아이템·평점·밈 문서, 예전 신고) null */
  targetContent: string | null;
  reporterId: number;
  reporterNickname: string;
  createdAt: string;
  closedAt: string | null;
  closeAction: ClosedAction | null;
};

/** 신고·처리 사유. 백엔드 AccuseReason, AdminModerationReason과 같은 값이다 */
export const REASONS = [
  { slug: "sexual", label: "선정적" },
  { slug: "hate", label: "혐오·비하" },
  { slug: "ad", label: "광고" },
  { slug: "false_info", label: "허위 정보" },
  { slug: "etc", label: "기타" },
] as const;

export function reasonLabel(slug: string): string {
  return REASONS.find((reason) => reason.slug === slug)?.label ?? slug;
}

/** 신고 대상 종류 이름표. 백엔드 AccuseTargetType의 이름과 같다(신고 내역 응답은 typeLabel을 함께 주지만 받은 신고 응답은 slug만 준다) */
export const TYPE_LABELS: Record<AccuseType, string> = {
  memes: "밈 문서",
  "meme-interpretations": "밈 의견",
  "meme-comments": "밈 댓글",
  "item-questions": "질문 글",
  "item-recommendations": "추천 아이템",
  "item-comments": "아이템 댓글",
  "rating-reviews": "평점 후기",
};

export const CLOSE_ACTION_LABELS: Record<ClosedAction, string> = {
  dismissed: "기각",
  hidden: "숨김",
  warned: "경고",
  deleted: "삭제",
  ad_marked: "광고 표시",
  auto_hidden: "자동 숨김",
};

/** 공개(public)는 따로 보이지 않는다 */
export const STATUS_LABELS: Record<string, string> = {
  hidden: "숨김 상태",
  warned: "경고 상태",
  deleted: "삭제된 댓글",
  ad_marked: "운영자 확인 광고",
  content_hidden: "숨긴 콘텐츠의 후기",
};

/** 처리됨 보기의 기간. 첫 번째가 기본값이다. 3650은 API가 받는 가장 긴 기간이라 사실상 전체다 */
export const PERIODS = [
  { days: 90, label: "최근 90일" },
  { days: 365, label: "최근 1년" },
  { days: 3650, label: "전체 기간" },
] as const;

type Filter = { slug: string; label: string; types: AccuseType[] };

/** 탭과 그 안의 종류 필터. 주소는 ?tab=comment&filter=meme&status=closed&page=2 */
export const TABS: { slug: string; label: string; filters: [Filter, ...Filter[]] }[] = [
  {
    slug: "post",
    label: "게시물",
    filters: [
      {
        slug: "all",
        label: "전체",
        types: ["memes", "meme-interpretations", "item-questions", "item-recommendations", "rating-reviews"],
      },
      { slug: "meme", label: "밈", types: ["memes", "meme-interpretations"] },
      { slug: "item", label: "아이템", types: ["item-questions", "item-recommendations"] },
      { slug: "rating", label: "평점 후기", types: ["rating-reviews"] },
    ],
  },
  {
    slug: "comment",
    label: "댓글",
    filters: [
      { slug: "all", label: "전체", types: ["meme-comments", "item-comments"] },
      { slug: "meme", label: "밈 댓글", types: ["meme-comments"] },
      { slug: "item", label: "아이템 댓글", types: ["item-comments"] },
    ],
  },
];

/** 2026-11-24T10:15:30.123 → 2026.11.24 10:15 */
export function formatDateTime(value: string): string {
  const [date, time = ""] = value.split("T");
  return `${date.replaceAll("-", ".")} ${time.slice(0, 5)}`;
}
