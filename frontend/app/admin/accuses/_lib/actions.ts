import { REASONS, type AccuseSummary, type AccuseType, type CloseAction } from "@/app/admin/accuses/_lib/types";
import { apiFetch } from "@/lib/api/client";

/**
 * 관리자가 카드에서 할 수 있는 처리. 앞의 다섯은 대기 신고를 닫고, 뒤의 셋은 처리를 되돌린다(신고는 그대로).
 * confirm_auto_hide는 자동 숨김을 위반으로 확정한다(처리 값만 숨김으로 바꾼다)
 */
export type AccuseAction = CloseAction | "unhide" | "unwarn" | "unmark_ad" | "confirm_auto_hide";

type ActionInfo = {
  label: string;
  title: string;
  description: (accuse: AccuseSummary) => string;
  confirm: string;
  done: string;
  danger?: boolean;
};

const closes = (accuse: AccuseSummary) => `대기 중인 신고 ${accuse.count}건이 함께 처리돼요.`;

const ACTIONS: Record<AccuseAction, ActionInfo> = {
  dismissed: {
    label: "기각",
    title: "신고를 기각할까요?",
    description: (accuse) => `내용은 그대로 두고, 대기 중인 신고 ${accuse.count}건만 닫아요.`,
    confirm: "기각하기",
    done: "신고를 기각했어요",
  },
  hidden: {
    label: "숨김",
    title: "이 게시물을 숨길까요?",
    description: (accuse) => `숨기면 사용자 화면에서 보이지 않고, ${closes(accuse)}`,
    confirm: "숨기기",
    done: "게시물을 숨겼어요",
  },
  warned: {
    label: "경고",
    title: "이 단어를 경고로 표시할까요?",
    description: (accuse) =>
      `‘${accuse.contextTitle}’의 문서 전체에 경고가 붙고, 그 문서들의 대기 중인 신고가 함께 처리돼요.`,
    confirm: "경고하기",
    done: "단어를 경고로 표시했어요",
  },
  deleted: {
    label: "댓글 삭제",
    title: "이 댓글을 삭제할까요?",
    description: (accuse) => `삭제한 댓글은 되돌릴 수 없어요. ${closes(accuse)}`,
    confirm: "삭제하기",
    done: "댓글을 삭제했어요",
    danger: true,
  },
  ad_marked: {
    label: "광고로 표시",
    title: "이 추천 아이템을 광고로 표시할까요?",
    description: (accuse) =>
      `사용자 화면에 ‘운영자 확인 광고’가 붙고, 작성자는 이 표시를 끌 수 없어요. ${closes(accuse)}`,
    confirm: "광고로 표시",
    done: "광고로 표시했어요",
  },
  unhide: {
    label: "숨김 해제",
    title: "숨김을 해제할까요?",
    description: () => "사용자 화면에 다시 보여요. 처리한 신고는 그대로 닫혀 있어요.",
    confirm: "숨김 해제",
    done: "숨김을 해제했어요",
  },
  unwarn: {
    label: "경고 해제",
    title: "단어 경고를 해제할까요?",
    description: (accuse) =>
      `‘${accuse.contextTitle}’의 문서 전체에서 경고가 사라져요. 처리한 신고는 그대로 닫혀 있어요.`,
    confirm: "경고 해제",
    done: "경고를 해제했어요",
  },
  unmark_ad: {
    label: "광고 표시 해제",
    title: "광고 표시를 해제할까요?",
    description: () => "‘운영자 확인 광고’ 표시가 사라져요. 처리한 신고는 그대로 닫혀 있어요.",
    confirm: "표시 해제",
    done: "광고 표시를 해제했어요",
  },
  confirm_auto_hide: {
    label: "확정",
    title: "자동 숨김을 위반으로 확정할까요?",
    description: () => "이 신고가 조치 수에 들어가요. 글은 그대로 숨겨 두고, 작성자에게 알림을 다시 보내지 않아요.",
    confirm: "확정하기",
    done: "자동 숨김을 위반으로 확정했어요",
  },
};

export function isComment(type: AccuseType): boolean {
  return type === "meme-comments" || type === "item-comments";
}

/** 이 카드에서 보일 처리 이름과 확인 문구. 작성자가 먼저 지운 댓글이면 남은 신고만 닫는다고 알린다 */
export function actionInfo(action: AccuseAction, accuse: AccuseSummary): ActionInfo {
  if (action === "deleted" && accuse.status === "deleted") {
    return {
      label: "삭제로 처리",
      title: "신고를 삭제로 처리할까요?",
      description: () =>
        `작성자가 이미 지운 댓글이에요. 대기 중인 신고 ${accuse.count}건을 ‘삭제’로 닫고, 작성자에게는 알리지 않아요.`,
      confirm: "처리하기",
      done: "신고를 삭제로 처리했어요",
    };
  }
  return ACTIONS[action];
}

/** 처리 대기 카드에 보일 처리. 이미 그 상태거나 그 종류에 없는 처리는 뺀다. 기각은 언제나 할 수 있다 */
export function openActions({ type, status }: AccuseSummary): AccuseAction[] {
  const actions: AccuseAction[] = [];
  if (status === "public" || status === "warned") {
    if (type === "item-recommendations") {
      actions.push("ad_marked");
    }
    actions.push(isComment(type) ? "deleted" : "hidden");
    if (type === "memes" && status === "public") {
      actions.push("warned");
    }
  } else if (status === "ad_marked" || status === "content_hidden") {
    actions.push("hidden");
  } else if (status === "deleted") {
    actions.push("deleted");
  }
  actions.push("dismissed");
  return actions;
}

/** 처리됨 카드에 보일 되돌리기. 지금 상태로 정한다. 댓글 삭제는 되돌릴 수 없다 */
export function undoAction({ status }: AccuseSummary): AccuseAction | null {
  if (status === "hidden") return "unhide";
  if (status === "warned") return "unwarn";
  if (status === "ad_marked") return "unmark_ad";
  return null;
}

/**
 * 처리 사유를 고르게 할지. 숨기거나 지울 때는 종류와 상관없이 사유가 필수다.
 * 작성자가 이미 지운 댓글은 남은 신고만 닫고 사유를 쓸 곳이 없어서, 묻지 않고 기본값(topReason)을 보낸다
 */
export function needsReason(action: AccuseAction, { status }: AccuseSummary): boolean {
  return action === "hidden" || (action === "deleted" && status !== "deleted");
}

/** 고른 사유가 작성자 알림에 보이는지. 아이템·평점은 아직 작성자 알림이 없다 */
export function notifiesAuthor({ type }: AccuseSummary): boolean {
  return type.startsWith("meme");
}

/** 가장 많이 들어온 신고 사유. 처리 사유의 기본값으로 쓴다 */
export function topReason({ reasonCounts }: AccuseSummary): string {
  return REASONS.reduce((top, reason) =>
    (reasonCounts[reason.slug] ?? 0) > (reasonCounts[top.slug] ?? 0) ? reason : top,
  ).slug;
}

export function runAction(action: AccuseAction, { type, targetId }: AccuseSummary, reason: string): Promise<void> {
  const target = `/api/admin/moderation/${type}/${targetId}`;
  switch (action) {
    case "dismissed":
      return apiFetch(`/api/admin/accuses/${type}/${targetId}/dismiss`, { method: "POST" });
    case "hidden":
      return apiFetch(`${target}/visibility`, { method: "PUT", body: { hidden: true, reason } });
    case "unhide":
      return apiFetch(`${target}/visibility`, { method: "PUT", body: { hidden: false } });
    case "warned":
    case "unwarn":
      return apiFetch(`${target}/warning`, { method: "PUT", body: { warned: action === "warned" } });
    case "deleted":
      return apiFetch(target, { method: "DELETE", body: { reason } });
    case "ad_marked":
    case "unmark_ad":
      return apiFetch(`${target}/ad`, { method: "PUT", body: { marked: action === "ad_marked" } });
    case "confirm_auto_hide":
      return apiFetch(`/api/admin/accuses/${type}/${targetId}/confirm-auto-hide`, { method: "POST" });
  }
}
