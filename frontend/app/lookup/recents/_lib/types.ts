import type { Meme } from "@/app/lookup/_lib/types";

/** 문서 목록(GET /api/lookup/memes)의 한 건 */
export type MemeSummary = Omit<Meme, "mine" | "accusedByMe"> & {
  /** 공개 의견 수. 1개 이상인 문서만 온다 */
  opinionCount: number;
  /** 동의가 가장 많은 의견. 조회하는 사이 의견이 모두 숨겨지면 null */
  topOpinion: {
    id: number;
    meaning: string;
    /** 의견 본문 전체. 카드는 두 줄까지만 보인다 */
    content: string;
    /** 사용 예문. 없으면 빈 배열 */
    examples: string[];
    authorNickname: string;
    agreeCount: number;
    /** 대댓글은 세지 않는다 */
    commentCount: number;
    createdAt: string;
  } | null;
};

/** 첫 번째가 기본값이다. slug는 백엔드 MemeSort와 같다 */
export const MEME_SORTS = [
  { slug: "latest", label: "최근 등록순" },
  { slug: "opinions", label: "의견 많은순" },
] as const;

/** 첫 번째가 기본값이다. slug는 백엔드 MemeSite와 같다 */
export const MEME_SITES = [
  { slug: "all", label: "전체 사이트" },
  { slug: "youtube", label: "YouTube" },
  { slug: "instagram", label: "Instagram" },
  { slug: "tiktok", label: "TikTok" },
  { slug: "threads", label: "Threads" },
  { slug: "x", label: "X" },
  { slug: "other", label: "기타" },
] as const;

export type MemeSort = (typeof MEME_SORTS)[number]["slug"];
export type MemeSite = (typeof MEME_SITES)[number]["slug"];

/** 목록 주소. 기본값은 주소에 쓰지 않는다. 정렬이나 사이트를 바꾸면 첫 페이지부터 본다 */
export function recentsHref(site: MemeSite, sort: MemeSort): string {
  const params = new URLSearchParams();
  if (site !== "all") {
    params.set("site", site);
  }
  if (sort !== "latest") {
    params.set("sort", sort);
  }
  return params.size > 0 ? `/lookup/recents?${params}` : "/lookup/recents";
}
