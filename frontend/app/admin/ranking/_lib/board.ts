// 순위 편집판의 자료 구조와 규칙. 화면(RankingBoardEditor)은 이 파일의 함수로만 줄을 바꾼다.
// 편집판의 줄 목록은 1~10위 열 줄과 그 뒤의 10위 밖 순위(관리자 조회가 모두 준다)다. 목록의 순서가 곧 순위다.
// 고치는 것은 앞의 열 줄뿐이다. 순위를 빼면 아래 줄이 올라오고 10위가 빈 줄이 된다(removeSlot).
// 빈 줄이 있으면 10위 밖의 순위를 끌어다 원하는 자리에 넣을 수 있다(insertOutside).
// 맨 아래쪽 빈 줄을 그대로 두고 적용하면 그 순위는 빈 채로 남는다. 10위 밖이 올라와 채우지 않는다(서버가 10위 밖을 11위부터 매긴다).
// 10위 밖은 순위 순서대로 열 줄 뒤에 남는다. 수집한 순위가 10개보다 적으면 열 줄을 빈 줄로 채운다.
import type { RankingSnapshot } from "@/app/ranking/_lib/types";

/** 편집판의 줄 수(1~10위) */
export const SLOT_COUNT = 10;
/** 백엔드 RankingImportRules.KEYWORD_MAX_LENGTH */
export const KEYWORD_MAX_LENGTH = 255;
/** 백엔드 TrendRankingLink.URL_MAX_LENGTH, TITLE_MAX_LENGTH */
export const LINK_URL_MAX_LENGTH = 500;
export const LINK_TITLE_MAX_LENGTH = 255;

export type BoardLink = {
  /** 화면에서 줄을 구분하는 값. 수집한 링크는 id로, 새로 넣은 링크는 일련번호로 만든다 */
  key: string;
  title: string | null;
  url: string;
  /** 관리자가 바꾼 썸네일은 고른 파일의 미리보기 주소(blob:)다 */
  thumbnailUrl: string | null;
};

export type BoardSlot = {
  key: string;
  /** 수집한 순위면 true. 관리자가 빈 줄에 직접 넣은 키워드(false)에는 '직접 입력' 표시를 붙인다 */
  collected: boolean;
  keyword: string;
  links: BoardLink[];
};

/**
 * 편집판 링크 줄에서 고쳤지만 아직 체크 버튼을 누르지 않은 값. 체크 버튼을 누르기 전까지 편집 중인 판(draft)에 넣지 않는다.
 * 제목은 입력칸에 보이는 한 줄 글자 그대로다
 */
export type LinkEdit = { title: string; url: string; thumbnailUrl: string | null };

let sequence = 0;

/** 새로 만든 줄·링크의 key. 수집한 것의 key(id)와 겹치지 않게 앞머리를 붙인다 */
function newKey(): string {
  sequence += 1;
  return `new-${sequence}`;
}

export function emptySlot(): BoardSlot {
  return { key: newKey(), collected: false, keyword: "", links: [] };
}

/** 빈 줄 열 개. 새 수집 일자를 추가했을 때의 편집판이다 */
export function emptySlots(): BoardSlot[] {
  return Array.from({ length: SLOT_COUNT }, emptySlot);
}

export function newLink(url: string, title: string | null): BoardLink {
  return { key: newKey(), title, url, thumbnailUrl: null };
}

/**
 * 스냅샷을 줄 목록으로 바꾼다. 1~10위는 순위 번호의 자리에 두고, 순위가 없는 자리(수집 전, 10개보다 적게 수집)는 빈 줄이다.
 * 10위 밖의 순위는 그 뒤에 순위 순서대로 붙인다
 */
export function toSlots(snapshot: RankingSnapshot): BoardSlot[] {
  const slots = emptySlots();
  const outside: BoardSlot[] = [];
  for (const ranking of [...snapshot.rankings].sort((a, b) => a.rank - b.rank)) {
    const slot: BoardSlot = {
      key: `ranking-${ranking.id}`,
      collected: true,
      keyword: ranking.keyword,
      links: ranking.links.map((link) => ({
        key: `link-${link.id}`,
        title: link.title,
        url: link.url,
        thumbnailUrl: link.thumbnailUrl,
      })),
    };
    if (ranking.rank >= 1 && ranking.rank <= SLOT_COUNT) {
      slots[ranking.rank - 1] = slot;
    } else if (ranking.rank > SLOT_COUNT) {
      outside.push(slot);
    }
  }
  return [...slots, ...outside];
}

/** index 번째 줄(1~10위)을 뺀다. 아래 줄이 한 칸씩 올라오고, 열 줄의 맨 아래(10위)가 빈 줄이 된다. 10위 밖은 그대로다 */
export function removeSlot(slots: BoardSlot[], index: number): BoardSlot[] {
  const shown = slots.slice(0, SLOT_COUNT).filter((_, i) => i !== index);
  return [...shown, emptySlot(), ...slots.slice(SLOT_COUNT)];
}

/**
 * 10위 밖의 순위를 to 자리(0부터)에 넣을 때 대신 없앨 빈 줄의 순서. 놓은 줄이 비어 있으면 그 줄,
 * 아니면 그 아래의 첫 빈 줄, 아래에 없으면 그 위의 가장 가까운 빈 줄이다. 열 줄에 빈 줄이 없으면 -1(넣을 수 없다)
 */
export function emptyTarget(slots: BoardSlot[], to: number): number {
  const shown = slots.slice(0, SLOT_COUNT);
  if (shown[to] && isEmptySlot(shown[to])) {
    return to;
  }
  const below = shown.findIndex((slot, i) => i > to && isEmptySlot(slot));
  return below !== -1 ? below : shown.findLastIndex((slot, i) => i < to && isEmptySlot(slot));
}

/** 열 줄(1~10위)에 빈 줄이 있는지. 있어야 10위 밖의 순위를 끌어다 넣을 수 있다 */
export function hasEmptySlot(slots: BoardSlot[]): boolean {
  return slots.slice(0, SLOT_COUNT).some(isEmptySlot);
}

/**
 * from 번째(10위 밖, 줄 목록의 순서) 순위를 to 자리(0부터, 1~10위)에 넣는다. 빈 줄 하나(emptyTarget)가 없어지고,
 * 그 사이의 줄은 한 칸씩 밀린다. 빈 줄이 위에 있었으면 사이의 줄이 올라오므로 넣은 순위는 놓은 줄의 아래에 들어간다.
 * 넣은 순위는 링크와 함께 옮기고, 10위 밖 목록에서는 빠진다. 빈 줄이 없거나 범위를 벗어나면 그대로 돌려준다
 */
export function insertOutside(slots: BoardSlot[], from: number, to: number): BoardSlot[] {
  const empty = emptyTarget(slots, to);
  if (from < SLOT_COUNT || from >= slots.length || to < 0 || to >= SLOT_COUNT || empty === -1) {
    return slots;
  }
  const shown = slots.slice(0, SLOT_COUNT).filter((_, i) => i !== empty);
  shown.splice(to, 0, slots[from]);
  return [...shown, ...slots.slice(SLOT_COUNT).filter((_, i) => i + SLOT_COUNT !== from)];
}

/** 키워드도 링크도 없는 줄 */
export function isEmptySlot(slot: BoardSlot): boolean {
  return slot.keyword.trim() === "" && slot.links.length === 0;
}

/**
 * from 번째를 빼서 to 자리에 끼운다. 사이의 것은 한 칸씩 밀린다. 예: 3위를 1위로 → 1·2위가 2·3위가 된다.
 * 순위 줄과 한 순위 안의 링크 순서를 바꿀 때 쓴다. 범위를 벗어나면 그대로 돌려준다
 */
export function moveItem<T>(items: T[], from: number, to: number): T[] {
  if (from === to || from < 0 || from >= items.length || to < 0 || to >= items.length) {
    return items;
  }
  const next = [...items];
  const [moved] = next.splice(from, 1);
  next.splice(to, 0, moved);
  return next;
}

/** key가 linkKey인 링크의 값을 바꾼다. 그 링크가 없으면(빠진 순위의 링크 등) 그대로 돌려준다 */
export function patchLink(slots: BoardSlot[], linkKey: string, patch: Partial<BoardLink>): BoardSlot[] {
  if (!slots.some((slot) => slot.links.some((link) => link.key === linkKey))) {
    return slots;
  }
  return slots.map((slot) => ({
    ...slot,
    links: slot.links.map((link) => (link.key === linkKey ? { ...link, ...patch } : link)),
  }));
}

/** 게시물 제목(캡션)에는 줄바꿈이 섞여 있다. 한 줄 입력칸에 넣을 수 있게 줄바꿈을 빈칸 하나로 바꾼다 */
export function singleLine(text: string | null): string {
  return (text ?? "").replace(/\s*[\r\n]+\s*/g, " ").trim();
}

/** 링크 줄에서 고친 값이 그 링크와 다른지(체크 버튼이 짙어지는 조건) */
export function linkEditChanged(link: BoardLink, edit: LinkEdit | undefined): boolean {
  return (
    edit !== undefined &&
    (edit.title.trim() !== singleLine(link.title) ||
      edit.url.trim() !== link.url ||
      edit.thumbnailUrl !== link.thumbnailUrl)
  );
}

/** slots에 든 링크 중 링크 줄에서 고치고 아직 적용하지 않은 것이 있는지. 빠진 링크의 것은 세지 않는다 */
export function hasLinkEdits(slots: BoardSlot[], edits: Record<string, LinkEdit>): boolean {
  return slots.some((slot) => slot.links.some((link) => linkEditChanged(link, edits[link.key])));
}

export function replaceSlot(slots: BoardSlot[], index: number, slot: BoardSlot): BoardSlot[] {
  return slots.map((current, i) => (i === index ? slot : current));
}

/** 두 편집판의 내용이 같은지(줄 순서, 키워드, 링크, 썸네일) */
export function sameSlots(a: BoardSlot[], b: BoardSlot[]): boolean {
  return a === b || JSON.stringify(a) === JSON.stringify(b);
}

/**
 * 적용하기 전에 1~10위 열 줄을 본다. 문제가 없으면 빈 배열.
 * - 링크만 있고 키워드가 없는 줄
 * - 순위 사이의 빈 줄(아래에 순위가 더 있는데 비어 있는 줄). 맨 아래쪽 빈 줄은 괜찮다(그 순위는 빈 채로 저장된다)
 * - 열 줄이 모두 빈 경우(화면에 순위가 하나도 나오지 않게 된다)
 * - 같은 키워드(대소문자만 달라도 같다고 본다. CSV 업로드도 하나로 합친다)
 * 10위 밖의 순위와 같은 키워드는 보지 않는다. 빈 줄에 넣은 새 키워드가 10위 밖에 있으면 서버가 그 순위를 끌어 올린다
 */
export function validateSlots(slots: BoardSlot[]): string[] {
  const errors: string[] = [];
  const shown = slots.slice(0, SLOT_COUNT);
  const lastFilled = shown.findLastIndex((slot) => slot.keyword.trim() !== "");
  const seen = new Map<string, number>();
  if (lastFilled === -1 && shown.every((slot) => slot.links.length === 0)) {
    return ["1~10위가 모두 비어 있습니다. 키워드를 하나 이상 넣어 주세요."];
  }

  shown.forEach((slot, index) => {
    const rank = index + 1;
    const keyword = slot.keyword.trim();
    if (keyword === "") {
      if (slot.links.length > 0) {
        errors.push(`${rank}위: 링크만 있고 키워드가 없습니다. 키워드를 넣어 주세요.`);
      } else if (index < lastFilled) {
        errors.push(`${rank}위가 비어 있습니다. 키워드를 넣거나 아래 순위를 끌어 올려 주세요.`);
      }
      return;
    }
    const normalized = keyword.toLowerCase();
    const first = seen.get(normalized);
    if (first !== undefined) {
      errors.push(`${first}위와 ${rank}위의 키워드가 같습니다: ${keyword}`);
    } else {
      seen.set(normalized, rank);
    }
  });
  return errors;
}

/**
 * 링크 주소 검사. 문제가 없으면 null. http·https 주소만 받는다(javascript: 같은 주소가 링크로 들어가지 않게).
 * 있던 링크의 주소를 고칠 때는 그 링크의 key를 exceptKey로 넘겨, 자기 자신과 겹친다고 보지 않게 한다
 */
export function linkUrlError(url: string, slot: BoardSlot, exceptKey?: string): string | null {
  if (url === "") {
    return "링크 주소를 넣어 주세요.";
  }
  if (url.length > LINK_URL_MAX_LENGTH) {
    return `주소는 ${LINK_URL_MAX_LENGTH}자까지 넣을 수 있습니다.`;
  }
  let parsed: URL;
  try {
    parsed = new URL(url);
  } catch {
    return "주소 형식이 아닙니다. https://로 시작하는 주소를 넣어 주세요.";
  }
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    return "http 또는 https 주소만 넣을 수 있습니다.";
  }
  if (slot.links.some((link) => link.key !== exceptKey && link.url === url)) {
    return "이 순위에 이미 있는 링크입니다.";
  }
  return null;
}
