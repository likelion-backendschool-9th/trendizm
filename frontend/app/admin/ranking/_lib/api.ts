// 순위 편집판 저장 API(/api/admin/rankings). 요청 형식은 백엔드 ranking 도메인의 adapter/in/web/dto와 같다.
// 편집판의 key에서 서버 id를 꺼낸다: 수집한 순위는 ranking-{id}, 링크는 link-{id}, 화면에서 새로 넣은 것은 new-N(id 없음).
import { SLOT_COUNT, type BoardLink, type BoardSlot } from "@/app/admin/ranking/_lib/board";
import type { RankingLink, RankingSnapshot } from "@/app/ranking/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

/** 썸네일로 올릴 수 있는 파일(백엔드 global.web.ImageType, RankingThumbnailServiceImpl.MAX_UPLOAD_BYTES) */
export const THUMBNAIL_TYPES = ["image/jpeg", "image/png", "image/webp", "image/gif"];
export const THUMBNAIL_MAX_BYTES = 5 * 1024 * 1024;

/** 링크 한 줄의 체크 버튼이 바꾸는 값 */
export type LinkPatch = Pick<BoardLink, "title" | "url" | "thumbnailUrl">;

/** PUT·POST 본문의 순위 한 줄(RankingBoardItem). 순서가 순위다 */
type RankingBoardItem = {
  id: number | null;
  keyword: string;
  links: { id: number | null; title: string | null; url: string }[];
};

/** key가 `${prefix}-{id}`면 id, 화면에서 새로 넣은 것(new-N)이면 null */
export function savedId(key: string, prefix: "ranking" | "link"): number | null {
  const match = new RegExp(`^${prefix}-(\\d+)$`).exec(key);
  return match ? Number(match[1]) : null;
}

/**
 * 편집판을 요청 본문으로 바꾼다. 1~10위 열 줄 중 키워드가 있는 줄만 순서대로 넣는다(validateSlots가 순위 사이의 빈 줄을 먼저 막는다).
 * 키워드를 지운 줄은 빠지므로 서버가 그 순위를 지운다. 10위 밖에서 올라온 순위도 id로 보내 그 자리로 끌어 올린다.
 * 10위 밖에 남은 순위는 보내지 않는다(서버가 그대로 두고 뒤로 번호를 다시 매긴다).
 * 링크 제목은 그대로 보낸다(줄바꿈이 있어도 서버가 그대로 저장한다)
 */
function toBoardItems(slots: BoardSlot[]): RankingBoardItem[] {
  return slots
    .slice(0, SLOT_COUNT)
    .filter((slot) => slot.keyword.trim() !== "")
    .map((slot) => ({
      id: savedId(slot.key, "ranking"),
      keyword: slot.keyword.trim(),
      links: slot.links.map((link) => ({ id: savedId(link.key, "link"), title: link.title, url: link.url.trim() })),
    }));
}

/**
 * PUT /api/admin/rankings: 가장 최근 수집분의 1~10위를 통째로 저장한다. collectedAt은 불러온 수집분의 수집 시각이다.
 * 그사이 새 수집분이 올라왔으면 409 RANKING_SNAPSHOT_CHANGED. 10위 밖의 순위는 지우지 않고 뒤로 번호만 다시 매긴다
 */
export function saveRankingBoard(
  platform: string,
  category: string,
  collectedAt: string,
  slots: BoardSlot[],
): Promise<RankingSnapshot> {
  const query = new URLSearchParams({ platform, category });
  return apiFetch<RankingSnapshot>(`/api/admin/rankings?${query}`, {
    method: "PUT",
    body: { collectedAt, rankings: toBoardItems(slots) },
  });
}

/** POST /api/admin/rankings/new: 새 수집분으로 저장한다. 수집 시각은 서버가 정한다(저장한 시각) */
export function createRankingSnapshot(platform: string, category: string, slots: BoardSlot[]): Promise<RankingSnapshot> {
  const query = new URLSearchParams({ platform, category });
  return apiFetch<RankingSnapshot>(`/api/admin/rankings/new?${query}`, {
    method: "POST",
    body: { rankings: toBoardItems(slots) },
  });
}

/** PATCH /api/admin/rankings/links/{linkId}: 저장된 링크 하나의 제목·주소 */
export function updateRankingLink(linkId: number, title: string | null, url: string): Promise<RankingLink> {
  return apiFetch<RankingLink>(`/api/admin/rankings/links/${linkId}`, { method: "PATCH", body: { title, url } });
}

/** PUT /api/admin/rankings/links/{linkId}/thumbnail: 고른 파일을 그대로(multipart 아님) 썸네일로 올린다 */
export function uploadRankingThumbnail(linkId: number, file: File): Promise<RankingLink> {
  return apiFetch<RankingLink>(`/api/admin/rankings/links/${linkId}/thumbnail`, {
    method: "PUT",
    headers: { "Content-Type": file.type },
    body: file,
  });
}

/**
 * DELETE /api/admin/rankings/links/{linkId}/thumbnail: 썸네일을 지운다(thumbnailUrl null). 서버가 저장한 파일도 지운다.
 * 썸네일 파이프라인이 있는 플랫폼(YouTube·Instagram·TikTok)의 링크는 다음 썸네일 받아오기 때 다시 받아 올 수 있다
 */
export function deleteRankingThumbnail(linkId: number): Promise<RankingLink> {
  return apiFetch<RankingLink>(`/api/admin/rankings/links/${linkId}/thumbnail`, { method: "DELETE" });
}

/** 썸네일로 고른 파일 검사. 문제가 없으면 null */
export function thumbnailFileError(file: File): string | null {
  if (!THUMBNAIL_TYPES.includes(file.type)) {
    return "jpg·png·webp·gif 이미지만 썸네일로 고를 수 있습니다.";
  }
  if (file.size > THUMBNAIL_MAX_BYTES) {
    return "썸네일 이미지는 5MB까지 올릴 수 있습니다.";
  }
  return null;
}

const FIELD_LABELS: Record<string, string> = { keyword: "키워드", title: "제목", url: "주소", collectedAt: "수집 시각" };

/**
 * 실패를 안내 문장으로 바꾼다. 입력값 오류(400)면 항목별 오류도 붙인다.
 * 항목 이름은 rankings[0].links[1].url 같은 형식이라 "1위 2번째 링크 주소"처럼 바꾼다
 */
export function errorMessages(caught: unknown, fallback: string): string[] {
  if (!(caught instanceof ApiError)) {
    return [caught instanceof Error && caught.message ? caught.message : fallback];
  }
  return [
    caught.message,
    ...caught.errors.map((error) => {
      const field = error.field
        .replace(/^rankings\[(\d+)\]/, (_, index: string) => `${Number(index) + 1}위`)
        .replace(/\.?links\[(\d+)\]/, (_, index: string) => ` ${Number(index) + 1}번째 링크`)
        .replace(/\.?(keyword|title|url|collectedAt)$/, (_, name: string) => ` ${FIELD_LABELS[name]}`)
        .trim();
      return `${field}: ${error.message}`;
    }),
  ];
}
