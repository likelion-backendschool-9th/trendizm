"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import AdminPage from "@/app/admin/components/AdminPage";
import { AdminHeading } from "@/app/admin/components/AdminParts";
import RankingBoardEditor from "@/app/admin/ranking/_components/RankingBoardEditor";
import RankingCategoryEditor from "@/app/admin/ranking/_components/RankingCategoryEditor";
import RankingCsvUpload from "@/app/admin/ranking/_components/RankingCsvUpload";
import RankingThumbnailRefresh from "@/app/admin/ranking/_components/RankingThumbnailRefresh";
import RankingUncategorized from "@/app/admin/ranking/_components/RankingUncategorized";
import {
  createRankingSnapshot,
  deleteRankingThumbnail,
  errorMessages,
  saveRankingBoard,
  savedId,
  updateRankingLink,
  uploadRankingThumbnail,
  type LinkPatch,
} from "@/app/admin/ranking/_lib/api";
import {
  SLOT_COUNT,
  emptySlots,
  hasLinkEdits,
  isEmptySlot,
  patchLink,
  sameSlots,
  toSlots,
  type BoardSlot,
  type LinkEdit,
} from "@/app/admin/ranking/_lib/board";
import { UNCATEGORIZED_SLUG } from "@/app/admin/ranking/_lib/types";
import styles from "@/app/admin/ranking/page.module.css";
import type { RankingCategory, RankingLink, RankingSnapshot, RankingTabs } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

/** 플랫폼·카테고리 하나의 편집판 */
type Board = {
  collectedAt: string | null;
  /** 마지막으로 적용한 열 줄. 처음에는 서버에서 받은 순위다 */
  applied: BoardSlot[];
  /** 편집 중인 열 줄 */
  draft: BoardSlot[];
  /**
   * '새 컬렉션 일자 추가'로 만든 새 수집분. 있으면 편집판은 수집한 순위 대신 이것을 보인다(빈 열 줄에서 시작).
   * collectedAt은 추가를 누른 시각이다. 되돌리면 null이 되고 수집한 순위로 돌아간다
   */
  fresh: { collectedAt: string; slots: BoardSlot[] } | null;
  /**
   * 링크 key → 편집판 링크 줄에서 고치고 아직 체크 버튼을 누르지 않은 값.
   * 줄 안에만 두면 다른 카테고리를 보고 오거나 '다시 불러오기' 전에 확인할 때 보이지 않아서 여기 모은다
   */
  linkEdits: Record<string, LinkEdit>;
  /** CSV를 올릴 때 적용하지 않은 변경이 있어 다시 불러오지 않고 남겨 둔 편집판인지. 올린 수집분보다 예전 것일 수 있다 */
  outdated: boolean;
};

type BoardEntry = { state: "ready"; board: Board } | { state: "error"; message: string };

/** 확인 창. 적용하지 않은 변경이 있는데 다시 불러오거나 다른 화면으로 옮기려 할 때 연다 */
type Confirm = { kind: "reload"; boardKey: string } | { kind: "leave"; href: string };

function readyBoard(snapshot: RankingSnapshot): Board {
  const slots = toSlots(snapshot);
  return { collectedAt: snapshot.collectedAt, applied: slots, draft: slots, fresh: null, linkEdits: {}, outdated: false };
}

/**
 * 적용하지 않은 변경이 있는지. 다시 불러오거나 화면을 떠나면 사라지는 것이다.
 * 위쪽 '적용'을 기다리는 변경, 새 수집 일자에 넣은 값, 링크 줄에서 고치고 체크 버튼을 누르지 않은 값을 모두 센다
 */
function hasUnsaved(board: Board): boolean {
  return (
    !sameSlots(board.draft, board.applied) ||
    (board.fresh?.slots.some((slot) => !isEmptySlot(slot)) ?? false) ||
    hasLinkEdits(board.draft, board.linkEdits) ||
    (board.fresh !== null && hasLinkEdits(board.fresh.slots, board.linkEdits))
  );
}

/** 이 편집판을 버리고 다시 불러와도 되는지. 불러오지 못한 편집판은 다시 시도한다 */
function reloadable(entry: BoardEntry): boolean {
  return entry.state === "error" || !hasUnsaved(entry.board);
}

/** 플랫폼 하나의 카테고리 목록(GET /api/admin/rankings/tabs?platform=, 미분류 포함). 카테고리는 플랫폼마다 따로 있다 */
type CategoryEntry = { state: "ready"; categories: RankingCategory[] } | { state: "error"; message: string };

// 관리자 · 플랫폼별 트렌드 순위 관리 (admin/ranking)
// 와이어프레임에는 없는 화면이다. 내용을 모두 브라우저에서 불러오고 고치므로 클라이언트 컴포넌트다.
// - 왼쪽(2/3): 플랫폼·카테고리를 골라 가장 최근 1~10위와 관련 링크를 한눈에 보고 고치는 편집판.
//   위쪽 '적용'은 편집판 전체를 저장하고(applyBoard), 링크 줄의 체크 버튼은 그 링크만 바로 저장한다(applyLink).
// - 오른쪽(1/3): 수집 결과를 서버에 반영하는 두 가지(CSV 업로드, 관련 링크 썸네일 받아오기)를 위아래로 둔다.
// 편집판은 플랫폼·카테고리마다 따로 기억해 두어서, 다른 카테고리를 보고 돌아와도 고치던 내용이 남아 있다.
// 플랫폼·카테고리와 순위는 관리자 조회 API(GET /api/admin/rankings/tabs, GET /api/admin/rankings)로 받는다.
// 공개 조회와 같지만 미분류 카테고리도 준다(카테고리 칩의 맨 뒤).
// 카테고리는 플랫폼마다 따로 있어서, 플랫폼을 고를 때마다 그 플랫폼의 것(GET /api/admin/rankings/tabs?platform=)을 받아 기억해 둔다.
// 그 플랫폼에 카테고리가 하나도 없으면 다른 플랫폼의 것을 보이지 않고 '카테고리가 없습니다' 화면을 보인다.
// 미분류를 고르면 편집판 대신 키워드 목록과 링크 목록을 보여 주는 보기(RankingUncategorized)를 보인다.
// 미분류에서는 있는 링크의 제목·주소·썸네일만 고친다. 순위·키워드를 바꾸거나 링크를 넣고 빼지 않으며,
// 서버도 미분류의 편집판 저장(PUT)·새 수집분(POST /new)을 받지 않는다. 그래서 링크마다 applyLink로 저장한다.
// 카테고리 알약 오른쪽 끝의 '카테고리 편집'(RankingCategoryEditor)에서 그 플랫폼의 카테고리를 추가·수정·삭제하고 순서를 바꾼다. 고친 내용은 모달의 '적용'을 눌러야 서버에 반영된다.
// 적용하지 않은 변경은 말없이 버리지 않는다.
// - '다시 불러오기': 버려도 되는지 먼저 묻는다.
// - CSV 업로드·썸네일 받아오기가 끝나면 변경이 없는 편집판만 다시 불러오고, 고치던 편집판은 남긴다.
// - 새로 고침·창 닫기는 브라우저의 확인 창(beforeunload)을, 이 사이트 안의 링크는 확인 창(Modal)을 띄운다.
//   다른 화면으로 옮겨도 Next가 이 화면을 숨겨 두기만 해서(cacheComponents의 Activity) 돌아오면 그대로다.
//   다만 Next는 보이는 화면까지 셋만 남기므로, 그 뒤 다른 관리자 화면을 세 곳 들르면 이 화면이 지워져 서버 값으로 새로 불러온다.
//   남기는 순서는 방문 기록이 아니라 최근에 본 순서라 뒤로 가기로 돌아와도 같다.
//   브라우저의 뒤로 가기와 모바일 관리자 메뉴(select)는 막지 못하고, 숨겨진 동안에는 새로 고침·창 닫기도 묻지 않는다(효과가 풀린다).
export default function AdminRankingPage() {
  const router = useRouter();
  // 플랫폼 탭(카테고리 없이 받는다)
  const [tabs, setTabs] = useState<RankingTabs | null>(null);
  // 플랫폼 slug → 그 플랫폼의 카테고리. 없으면 아직 불러오지 않은 것이다
  const [categoriesByPlatform, setCategoriesByPlatform] = useState<Record<string, CategoryEntry>>({});
  const [tabsError, setTabsError] = useState<string | null>(null);
  // 탭 목록을 다시 불러올 때 1씩 올린다
  const [tabsAttempt, setTabsAttempt] = useState(0);
  // 고른 플랫폼·카테고리 slug. 고르기 전(null)에는 첫 번째 것을 본다
  const [platformSlug, setPlatformSlug] = useState<string | null>(null);
  const [categorySlug, setCategorySlug] = useState<string | null>(null);
  // "플랫폼 slug/카테고리 slug" → 편집판. 없으면 아직 불러오지 않은 것이다
  const [boards, setBoards] = useState<Record<string, BoardEntry>>({});
  // '카테고리 편집' 모달이 열려 있는지
  const [editingCategories, setEditingCategories] = useState(false);
  // 썸네일 미리보기로 만든 주소(blob:) → 고른 파일. 적용할 때 이 파일을 올리고, 올린 뒤에 주소를 푼다.
  // 화면을 떠날 때 한꺼번에 풀지 않는 것은, 다른 화면으로 옮겨도 이 화면이 숨겨지기만 해서(위 머리말) 돌아왔을 때 미리보기가 깨지기 때문이다.
  // 올리지 않고 버린 미리보기는 탭을 닫거나 새로 고칠 때 브라우저가 푼다
  const previewFiles = useRef(new Map<string, File>());
  const [confirm, setConfirm] = useState<Confirm | null>(null);

  useEffect(() => {
    let cancelled = false;
    apiFetch<RankingTabs>("/api/rankings/tabs")
      .then((next) => {
        if (!cancelled) {
          setTabs(next);
        }
      })
      .catch((caught) => {
        if (!cancelled) {
          setTabsError(errorMessage(caught, "플랫폼과 카테고리를 불러오지 못했습니다."));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [tabsAttempt]);

  function preview(file: File): string {
    const url = URL.createObjectURL(file);
    previewFiles.current.set(url, file);
    return url;
  }

  /** 미리보기 파일을 서버에 올리고, 다 쓴 미리보기 주소를 푼다. 실패하면 주소를 남겨 다시 올릴 수 있게 한다 */
  async function uploadPreview(linkId: number, previewUrl: string, file: File): Promise<RankingLink> {
    const uploaded = await uploadRankingThumbnail(linkId, file);
    previewFiles.current.delete(previewUrl);
    URL.revokeObjectURL(previewUrl);
    return uploaded;
  }

  const platform = tabs?.platforms.find((item) => item.slug === platformSlug) ?? tabs?.platforms[0] ?? null;
  const selectedPlatform = platform?.slug;
  const categoryEntry = selectedPlatform ? categoriesByPlatform[selectedPlatform] : undefined;
  const categories = categoryEntry?.state === "ready" ? categoryEntry.categories : [];
  // 고른 카테고리가 이 플랫폼에 없으면(다른 플랫폼에서 고른 것) 이 플랫폼의 첫 번째 것을 본다
  const category = categories.find((item) => item.slug === categorySlug) ?? categories[0] ?? null;
  const selectedCategory = category?.slug;
  const key = selectedPlatform && selectedCategory ? `${selectedPlatform}/${selectedCategory}` : null;
  const entry = key ? boards[key] : undefined;
  const loaded = entry !== undefined;

  // 고른 플랫폼의 카테고리를 아직 받지 않았으면 받는다. 실패하면 '다시 시도'가 기억을 지워 이 효과를 다시 돌린다
  const categoriesLoaded = categoryEntry !== undefined;
  useEffect(() => {
    if (!selectedPlatform || categoriesLoaded) {
      return;
    }
    let cancelled = false;
    const query = new URLSearchParams({ platform: selectedPlatform });
    apiFetch<RankingTabs>(`/api/admin/rankings/tabs?${query}`)
      .then((next) => {
        if (!cancelled) {
          setCategoriesByPlatform((prev) => ({
            ...prev,
            [selectedPlatform]: { state: "ready", categories: next.categories },
          }));
        }
      })
      .catch((caught) => {
        if (!cancelled) {
          setCategoriesByPlatform((prev) => ({
            ...prev,
            [selectedPlatform]: { state: "error", message: errorMessage(caught, "카테고리를 불러오지 못했습니다.") },
          }));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selectedPlatform, categoriesLoaded]);

  function reloadCategories(platformKey: string) {
    setCategoriesByPlatform((prev) => Object.fromEntries(Object.entries(prev).filter(([name]) => name !== platformKey)));
  }

  // 고른 플랫폼·카테고리의 편집판이 없으면 가장 최근 스냅샷을 불러온다. '다시 불러오기'는 편집판을 지워 이 효과를 다시 돌린다
  useEffect(() => {
    if (!selectedPlatform || !selectedCategory || loaded) {
      return;
    }
    let cancelled = false;
    const boardKey = `${selectedPlatform}/${selectedCategory}`;
    const query = new URLSearchParams({ platform: selectedPlatform, category: selectedCategory });
    apiFetch<RankingSnapshot>(`/api/admin/rankings?${query}`)
      .then((snapshot) => {
        if (!cancelled) {
          setBoards((prev) => ({ ...prev, [boardKey]: { state: "ready", board: readyBoard(snapshot) } }));
        }
      })
      .catch((caught) => {
        if (!cancelled) {
          setBoards((prev) => ({
            ...prev,
            [boardKey]: { state: "error", message: errorMessage(caught, "순위를 불러오지 못했습니다.") },
          }));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selectedPlatform, selectedCategory, loaded]);

  function updateBoard(boardKey: string, update: (board: Board) => Board) {
    setBoards((prev) => {
      const current = prev[boardKey];
      return current?.state === "ready"
        ? { ...prev, [boardKey]: { state: "ready", board: update(current.board) } }
        : prev;
    });
  }

  function reloadBoard(boardKey: string) {
    setBoards((prev) => Object.fromEntries(Object.entries(prev).filter(([name]) => name !== boardKey)));
  }

  // 편집판·미분류 보기의 '다시 불러오기'. 적용하지 않은 변경이 있으면 버려도 되는지 먼저 묻는다
  function requestReload(boardKey: string) {
    const current = boards[boardKey];
    if (current && !reloadable(current)) {
      setConfirm({ kind: "reload", boardKey });
      return;
    }
    reloadBoard(boardKey);
  }

  /**
   * '카테고리 편집'에서 적용한 뒤. 편집판은 "플랫폼/카테고리 slug"로 기억하므로
   * slug를 바꾼 카테고리의 편집판은 새 slug로 옮기고(고치던 내용을 남긴다), 지운 카테고리의 편집판은 버린다
   */
  function moveBoards(platformKey: string, next: RankingCategory[], renamed: { from: string; to: string }[]) {
    const renamedTo = new Map(renamed.map((change) => [change.from, change.to]));
    // 다른 카테고리가 새로 가져간 slug. 그 slug로 기억한 편집판은 지운 카테고리의 것이다
    const taken = new Set(renamed.map((change) => change.to));
    setBoards((prev) => {
      const result: Record<string, BoardEntry> = {};
      for (const [name, item] of Object.entries(prev)) {
        const [boardPlatform, boardCategory] = name.split("/");
        const to = renamedTo.get(boardCategory);
        if (boardPlatform !== platformKey) {
          result[name] = item;
        } else if (to !== undefined) {
          result[`${platformKey}/${to}`] = item;
        } else if (!taken.has(boardCategory) && next.some((category) => category.slug === boardCategory)) {
          result[name] = item;
        }
      }
      return result;
    });
  }

  /**
   * 편집판의 위쪽 '적용'. slots는 적용할 열 줄이다. 미분류는 서버가 받지 않아(RANKING_UNCATEGORIZED_LOCKED) 부르지 않는다.
   * 새 수집 일자를 쓰는 중이거나 아직 수집한 순위가 없으면 새 수집분으로(POST /new), 아니면 불러온 수집분에 저장한다(PUT).
   * 저장한 뒤 고른 썸네일(미리보기)이 남은 링크는 그 링크의 썸네일로 올리고, 편집판을 서버의 결과로 바꾼다.
   * 실패하면 ApiError를 던지고 편집판은 그대로 둔다. 돌려주는 문장은 적용 안내에 덧붙인다
   */
  async function applyBoard(boardKey: string, current: Board, slots: BoardSlot[]): Promise<string[]> {
    const [platformKey, categoryKey] = boardKey.split("/");
    const result =
      current.fresh === null && current.collectedAt !== null
        ? await saveRankingBoard(platformKey, categoryKey, current.collectedAt, slots)
        : await createRankingSnapshot(platformKey, categoryKey, slots);

    let next = toSlots(result);
    const messages: string[] = [];
    const sent = slots.slice(0, SLOT_COUNT).filter((slot) => slot.keyword.trim() !== "");
    for (const [index, slot] of sent.entries()) {
      // 보낸 순서가 곧 순위다
      const saved = result.rankings.find((ranking) => ranking.rank === index + 1);
      if (!saved) {
        continue;
      }
      // 새로 넣은 키워드가 10위 밖에 있던 것이면 서버가 그 순위를 끌어 올리고, 그 순위에 있던 링크도 남긴다
      if (
        savedId(slot.key, "ranking") === null &&
        saved.links.some((link) => !slot.links.some((sentLink) => sentLink.url.trim() === link.url))
      ) {
        messages.push(`${index + 1}위 ${saved.keyword}: 10위 밖에 있던 같은 키워드를 끌어 올려, 있던 링크도 함께 남겼습니다.`);
      }
      for (const link of slot.links) {
        if (!link.thumbnailUrl?.startsWith("blob:")) {
          continue;
        }
        const target = saved.links.find((savedLink) => savedLink.url === link.url.trim());
        const file = previewFiles.current.get(link.thumbnailUrl);
        if (!target || !file) {
          messages.push(`${index + 1}위 ${saved.keyword}: 고른 썸네일을 올리지 못했습니다. 링크 줄에서 다시 골라 주세요.`);
          continue;
        }
        try {
          const uploaded = await uploadPreview(target.id, link.thumbnailUrl, file);
          next = patchLink(next, `link-${target.id}`, { thumbnailUrl: uploaded.thumbnailUrl });
        } catch (caught) {
          const [reason] = errorMessages(caught, "썸네일을 올리지 못했습니다.");
          messages.push(`${index + 1}위 ${saved.keyword}: 썸네일을 올리지 못했습니다(${reason}). 링크 줄에서 다시 골라 주세요.`);
        }
      }
    }
    // 링크 줄에서 고치고 체크 버튼을 누르지 않은 값은 위쪽 '적용'이 보내지 않으므로 그대로 남긴다
    updateBoard(boardKey, (board) => ({
      collectedAt: result.collectedAt,
      applied: next,
      draft: next,
      fresh: null,
      linkEdits: board.linkEdits,
      outdated: false,
    }));
    return messages;
  }

  /**
   * 링크 한 줄의 체크 버튼. 저장된 링크(link-{id})면 바뀐 것만 바로 서버에 보낸다
   * (제목·주소는 PATCH, 고른 썸네일은 올리기, 비운 썸네일은 지우기). 미분류 보기의 '적용'도 바뀐 링크마다 이것을 부른다.
   * 편집 중인 판과 적용한 판을 같이 바꿔서, 위쪽 '적용'·'되돌리기'가 다루는 변경(순위, 키워드, 링크 추가·삭제)과 섞이지 않게 한다.
   * 화면에서 새로 넣은 링크는 아직 서버에 없어서 편집 중인 판에만 넣고, 위쪽 '적용'이 순위와 함께 저장한다.
   * 저장한 값(서버에 보내지 않았으면 넣은 값)을 돌려준다. 다 적용하면 그 줄에서 고친 값(linkEdits)을 지운다. 실패하면 ApiError를 던진다
   */
  async function applyLink(boardKey: string, current: Board, linkKey: string, patch: LinkPatch): Promise<LinkPatch> {
    const id = savedId(linkKey, "link");
    const before = current.applied.flatMap((slot) => slot.links).find((link) => link.key === linkKey);
    if (id === null || current.fresh || !before) {
      updateBoard(boardKey, (board) => ({
        ...(board.fresh
          ? { ...board, fresh: { ...board.fresh, slots: patchLink(board.fresh.slots, linkKey, patch) } }
          : { ...board, draft: patchLink(board.draft, linkKey, patch) }),
        linkEdits: withoutKey(board.linkEdits, linkKey),
      }));
      return patch;
    }
    const commit = (saved: LinkPatch, done: boolean) =>
      updateBoard(boardKey, (board) => ({
        ...board,
        draft: patchLink(board.draft, linkKey, saved),
        applied: patchLink(board.applied, linkKey, saved),
        linkEdits: done ? withoutKey(board.linkEdits, linkKey) : board.linkEdits,
      }));
    const thumbnailChanged = patch.thumbnailUrl !== before.thumbnailUrl;
    // 썸네일은 고른 파일(미리보기)을 올리거나, 비웠으면 지운다(서버가 저장한 파일도 지운다)
    const preview = thumbnailChanged && patch.thumbnailUrl?.startsWith("blob:") ? patch.thumbnailUrl : null;
    const clearing = thumbnailChanged && patch.thumbnailUrl === null;
    let saved: LinkPatch = { title: before.title, url: before.url, thumbnailUrl: before.thumbnailUrl };
    if (patch.title !== before.title || patch.url !== before.url) {
      saved = linkPatch(await updateRankingLink(id, patch.title, patch.url));
      // 썸네일을 올리거나 지우다 실패하면 고친 썸네일이 줄에 남아 다시 누를 수 있게, 고친 값은 다 저장한 뒤에 지운다
      commit(saved, preview === null && !clearing);
    } else if (preview === null && !clearing) {
      // 보낼 것이 없다(고친 값이 적용한 값과 같아졌다)
      commit(saved, true);
    }
    if (preview) {
      const file = previewFiles.current.get(preview);
      if (!file) {
        throw new Error("고른 파일을 찾지 못했습니다. 썸네일을 다시 골라 주세요.");
      }
      saved = linkPatch(await uploadPreview(id, preview, file));
      commit(saved, true);
    } else if (clearing) {
      saved = linkPatch(await deleteRankingThumbnail(id));
      commit(saved, true);
    }
    return saved;
  }

  /** 편집판 링크 줄에서 고친 값을 담는다. null이면 고친 값을 지운다(링크를 뺄 때) */
  function editLink(boardKey: string, linkKey: string, edit: LinkEdit | null) {
    updateBoard(boardKey, (board) => ({
      ...board,
      linkEdits: edit ? { ...board.linkEdits, [linkKey]: edit } : withoutKey(board.linkEdits, linkKey),
    }));
  }

  // 썸네일 갱신이 끝나면 적용하지 않은 변경이 없는 편집판만 다시 불러온다. 고치던 편집판은 그대로 두고, 관리자가 '다시 불러오기'를 누른다.
  // RankingThumbnailRefresh의 상태 조회 예약이 이 함수에 걸려 있어, 그릴 때마다 새로 만들지 않는다
  const reloadAfterThumbnails = useCallback(() => {
    setBoards((prev) => Object.fromEntries(Object.entries(prev).filter(([, item]) => !reloadable(item))));
  }, []);

  // CSV로 새 수집분이 들어오면 보던 순위는 지난 것일 수 있다. 변경이 없는 편집판은 다시 불러오고,
  // 고치던 편집판은 남긴 채 올린 수집분이 따로 있다고 알린다(편집판 위의 안내). 예전 수집분에 '적용'하면 서버가 거절한다
  function reloadAfterImport() {
    setBoards((prev) => {
      const kept: Record<string, BoardEntry> = {};
      for (const [name, item] of Object.entries(prev)) {
        if (item.state === "ready" && !reloadable(item)) {
          kept[name] = { state: "ready", board: { ...item.board, outdated: true } };
        }
      }
      return kept;
    });
  }

  // 적용하지 않은 변경이 있는 편집판. 하나라도 있으면 새로 고침·창 닫기·이 사이트 안의 링크를 누를 때 묻는다
  const unsavedKeys = Object.entries(boards).flatMap(([name, item]) => (reloadable(item) ? [] : [name]));
  const leaveGuarded = unsavedKeys.length > 0;

  useEffect(() => {
    if (!leaveGuarded) {
      return;
    }
    // 새로 고침, 창 닫기, 다른 사이트로 가기: 브라우저가 자기 확인 창을 띄운다(문구는 정할 수 없다)
    function warnUnload(event: BeforeUnloadEvent) {
      event.preventDefault();
    }
    // 이 사이트 안의 링크(관리자 메뉴, 경로, 로고 등): 이동을 멈추고 확인 창을 띄운다.
    // 캡처 단계에서 먼저 받아 preventDefault하면 next/link는 이동하지 않는다(defaultPrevented를 본다).
    // 새 탭으로 여는 것(target, 보조 키)과 같은 화면 안의 이동(#)은 이 화면이 남으므로 묻지 않는다
    function guardLink(event: MouseEvent) {
      if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
        return;
      }
      const anchor = event.target instanceof Element ? event.target.closest("a[href]") : null;
      if (!(anchor instanceof HTMLAnchorElement) || (anchor.target && anchor.target !== "_self") || anchor.hasAttribute("download")) {
        return;
      }
      const url = new URL(anchor.href);
      const here = window.location;
      if (url.origin !== here.origin || (url.pathname === here.pathname && url.search === here.search)) {
        return;
      }
      event.preventDefault();
      setConfirm({ kind: "leave", href: `${url.pathname}${url.search}${url.hash}` });
    }
    window.addEventListener("beforeunload", warnUnload);
    document.addEventListener("click", guardLink, true);
    return () => {
      window.removeEventListener("beforeunload", warnUnload);
      document.removeEventListener("click", guardLink, true);
    };
  }, [leaveGuarded]);

  /** "플랫폼 slug/카테고리 slug"를 화면에 보이는 이름으로. 예: Instagram 음식 */
  function boardLabel(boardKey: string): string {
    const [platformKey, categoryKey] = boardKey.split("/");
    const platformLabel = tabs?.platforms.find((item) => item.slug === platformKey)?.label ?? platformKey;
    const list = categoriesByPlatform[platformKey];
    const categoryTitle =
      (list?.state === "ready" ? list.categories.find((item) => item.slug === categoryKey)?.title : undefined) ??
      categoryKey;
    return `${platformLabel} ${categoryTitle}`;
  }

  const board = entry?.state === "ready" ? entry.board : null;
  const fresh = board?.fresh ?? null;

  return (
    <AdminPage
      title="플랫폼별 트렌드 순위 관리"
      current="플랫폼별 트렌드 순위 관리"
      description="플랫폼별 트렌드 순위의 수집 결과를 반영하고, 가장 최근 순위와 관련 링크를 관리합니다."
    >
      {!tabs && tabsError && (
        <div role="alert" className={`notice notice-danger ${styles.error}`}>
          <span>{tabsError}</span>
          <button
            type="button"
            className="btn btn-sm btn-secondary"
            onClick={() => {
              setTabsError(null);
              setTabsAttempt((attempt) => attempt + 1);
            }}
          >
            다시 시도
          </button>
        </div>
      )}

      {!tabs && !tabsError && (
        <div className={`skeleton ${styles.skeleton}`} aria-busy="true" aria-label="불러오는 중" />
      )}

      {tabs && (
        <div className={styles.layout}>
          {/* 왼쪽 2/3 */}
          <section className={styles.board}>
            <AdminHeading description="가장 최근에 수집한 1~10위와 관련 링크입니다. 고친 내용은 '적용'을 누르면 서버에 저장됩니다.">
              최근 순위
            </AdminHeading>

            <div role="group" aria-label="플랫폼" className="tabs">
              {tabs.platforms.map((item) => (
                <button
                  key={item.slug}
                  type="button"
                  className="tab"
                  aria-current={item.slug === selectedPlatform ? "true" : undefined}
                  onClick={() => setPlatformSlug(item.slug)}
                >
                  {item.label}
                </button>
              ))}
            </div>

            {/* 카테고리 알약 + 오른쪽 끝 '카테고리 편집'. 카테고리가 없어도 버튼은 보여서 여기서 추가할 수 있다 */}
            <div className={styles.categoryBar}>
              <div role="group" aria-label="카테고리" className="chip-group">
                {categories.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    className="chip"
                    aria-pressed={item.slug === selectedCategory}
                    onClick={() => setCategorySlug(item.slug)}
                  >
                    {item.title}
                  </button>
                ))}
              </div>
              {platform && categoryEntry?.state === "ready" && (
                <button
                  type="button"
                  className={`btn btn-sm btn-secondary ${styles.categoryEdit}`}
                  onClick={() => setEditingCategories(true)}
                >
                  <Icon name="edit" size={16} />
                  카테고리 편집
                </button>
              )}
            </div>

            {editingCategories && platform && categoryEntry?.state === "ready" && (
              // 열 때만 그려서, 열 때마다 서버에서 받은 목록으로 다시 시작한다. 고친 내용은 모달의 '적용'으로 한 번에 보낸다
              <RankingCategoryEditor
                onClose={() => setEditingCategories(false)}
                platform={platform}
                categories={categories}
                onApplied={(next, renamed) => {
                  const platformKey = platform.slug;
                  setCategoriesByPlatform((prev) => ({ ...prev, [platformKey]: { state: "ready", categories: next } }));
                  // slug를 바꾼 카테고리의 편집판은 새 slug로 옮기고, 고르던 카테고리면 고른 것도 새 slug로 옮긴다
                  moveBoards(platformKey, next, renamed);
                  const moved = renamed.find((change) => change.from === selectedCategory);
                  if (moved) {
                    setCategorySlug(moved.to);
                  }
                }}
              />
            )}

            {selectedPlatform && !categoryEntry && (
              <div className={`skeleton ${styles.skeleton}`} aria-busy="true" aria-label="카테고리를 불러오는 중" />
            )}

            {selectedPlatform && categoryEntry?.state === "error" && (
              <div role="alert" className={`notice notice-danger ${styles.error}`}>
                <span>{categoryEntry.message}</span>
                <button
                  type="button"
                  className="btn btn-sm btn-secondary"
                  onClick={() => reloadCategories(selectedPlatform)}
                >
                  다시 시도
                </button>
              </div>
            )}

            {categoryEntry?.state === "ready" && !key && (
              <div className="panel empty">
                <Icon name="trend" size={28} />
                <p className="empty-title">이 플랫폼에는 아직 카테고리가 없습니다.</p>
                <p>카테고리를 추가하면 이 자리에서 순위를 관리할 수 있습니다.</p>
                <button type="button" className="btn btn-sm btn-primary" onClick={() => setEditingCategories(true)}>
                  <Icon name="plus" size={16} />
                  카테고리 추가
                </button>
              </div>
            )}

            {key && !entry && (
              <div className={`skeleton ${styles.skeleton}`} aria-busy="true" aria-label="순위를 불러오는 중" />
            )}

            {key && entry?.state === "error" && (
              <div role="alert" className={`notice notice-danger ${styles.error}`}>
                <span>{entry.message}</span>
                <button type="button" className="btn btn-sm btn-secondary" onClick={() => reloadBoard(key)}>
                  다시 시도
                </button>
              </div>
            )}

            {key && board?.outdated && (
              <div role="status" className={`notice ${styles.outdated}`}>
                <Icon name="info" size={18} className={styles.noticeIcon} />
                <span>
                  CSV를 올릴 때 고치던 순위라 다시 불러오지 않고 남겨 두었습니다. 올린 수집분이 더 최근이면 &apos;적용&apos;이
                  거절됩니다. 올린 수집분을 보려면 &apos;다시 불러오기&apos;를 눌러 주세요.
                </span>
              </div>
            )}

            {key && board && selectedCategory === UNCATEGORIZED_SLUG && (
              // 미분류는 순위별 편집판 대신 키워드 목록과 링크 목록(관리자 표)으로 링크를 고친다. 플랫폼을 바꾸면 고른 키워드를 처음으로 돌린다
              // 미분류 보기는 1~10위만 다룬다. 10위 밖의 순위는 편집 중인 판 뒤에 그대로 둔다
              <RankingUncategorized
                key={key}
                slots={board.draft.slice(0, SLOT_COUNT)}
                applied={board.applied.slice(0, SLOT_COUNT)}
                dirty={!sameSlots(board.draft, board.applied)}
                collectedAt={board.collectedAt}
                onChange={(slots) =>
                  updateBoard(key, (current) => ({ ...current, draft: [...slots, ...current.draft.slice(SLOT_COUNT)] }))
                }
                onApplyLink={(linkKey, patch) => applyLink(key, board, linkKey, patch)}
                onRevert={() => updateBoard(key, (current) => ({ ...current, draft: current.applied }))}
                onReload={() => requestReload(key)}
                onPreview={preview}
              />
            )}

            {key && board && selectedCategory !== UNCATEGORIZED_SLUG && (
              // 플랫폼·카테고리를 바꾸면 펼친 입력칸과 안내를 처음 상태로 돌린다
              <RankingBoardEditor
                key={key}
                // 새 수집 일자를 추가했으면 그 빈 편집판을, 아니면 수집한 순위를 고친다
                slots={fresh ? fresh.slots : board.draft}
                dirty={
                  fresh ? fresh.slots.some((slot) => !isEmptySlot(slot)) : !sameSlots(board.draft, board.applied)
                }
                collectedAt={fresh ? fresh.collectedAt : board.collectedAt}
                // 새 수집 일자를 쓰는 동안에는 지금까지 수집돼 있던 것을 편집판 아래에 한 줄로 보인다
                previous={
                  fresh
                    ? {
                        collectedAt: board.collectedAt,
                        rankCount: board.applied.filter((slot) => !isEmptySlot(slot)).length,
                      }
                    : null
                }
                onAddCollection={() =>
                  updateBoard(key, (current) => ({ ...current, fresh: { collectedAt: localNow(), slots: emptySlots() } }))
                }
                onChange={(slots) =>
                  updateBoard(key, (current) =>
                    current.fresh ? { ...current, fresh: { ...current.fresh, slots } } : { ...current, draft: slots },
                  )
                }
                linkEdits={board.linkEdits}
                onEditLink={(linkKey, edit) => editLink(key, linkKey, edit)}
                onApplyLink={(linkKey, patch) => applyLink(key, board, linkKey, patch)}
                // 새 수집 일자를 쓰는 중이면 새 수집분으로 저장한다(applyBoard)
                onApply={(slots) => applyBoard(key, board, slots)}
                // 새 수집 일자를 쓰는 중이면 그것을 버리고 수집한 순위로, 아니면 적용하지 않은 변경을 버린다
                onRevert={() =>
                  updateBoard(key, (current) =>
                    current.fresh ? { ...current, fresh: null } : { ...current, draft: current.applied },
                  )
                }
                onReload={() => requestReload(key)}
                onPreview={preview}
              />
            )}
          </section>

          {/* 오른쪽 1/3 */}
          <section className={styles.side}>
            <AdminHeading description="새로 수집한 순위를 올리고, 관련 링크의 썸네일을 받아 옵니다. 서버에 바로 반영됩니다.">
              수집 결과 반영
            </AdminHeading>
            <div className={styles.tools}>
              {/* 새 스냅샷이 들어오면 보던 순위는 지난 것일 수 있어, 고치던 편집판만 남기고 다시 불러온다 */}
              <RankingCsvUpload platform={platform} onImported={reloadAfterImport} />
              <RankingThumbnailRefresh platform={platform} onFinished={reloadAfterThumbnails} />
            </div>
          </section>
        </div>
      )}

      <Modal
        open={confirm !== null}
        onClose={() => setConfirm(null)}
        title={confirm?.kind === "leave" ? "적용하지 않고 이 화면을 떠날까요?" : "고친 내용을 버리고 다시 불러올까요?"}
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setConfirm(null)}>
              계속 편집
            </button>
            <button
              type="button"
              className="btn btn-danger"
              onClick={() => {
                setConfirm(null);
                if (confirm?.kind === "leave") {
                  router.push(confirm.href);
                } else if (confirm?.kind === "reload") {
                  reloadBoard(confirm.boardKey);
                }
              }}
            >
              {confirm?.kind === "leave" ? "떠나기" : "버리고 다시 불러오기"}
            </button>
          </>
        }
      >
        {confirm?.kind === "leave" ? (
          <>
            <p>적용하지 않은 변경은 서버에 저장되지 않았습니다. 다른 화면에 다녀오는 동안 사라질 수 있습니다.</p>
            <p className={styles.unsavedList}>적용하지 않은 곳: {unsavedKeys.map(boardLabel).join(", ")}</p>
          </>
        ) : (
          "적용하지 않은 변경이 모두 사라지고, 서버에 저장된 순위를 다시 불러옵니다."
        )}
      </Modal>
    </AdminPage>
  );
}

/** 지금 시각을 순위 API의 시각과 같은 형식(시간대 없는 현지 시각)으로. 예: 2026-12-03T14:05:09 */
function localNow(): string {
  const now = new Date();
  const two = (value: number) => String(value).padStart(2, "0");
  return (
    `${now.getFullYear()}-${two(now.getMonth() + 1)}-${two(now.getDate())}` +
    `T${two(now.getHours())}:${two(now.getMinutes())}:${two(now.getSeconds())}`
  );
}

function withoutKey<T>(record: Record<string, T>, key: string): Record<string, T> {
  if (!(key in record)) {
    return record;
  }
  const next = { ...record };
  delete next[key];
  return next;
}

/** 서버가 준 링크에서 체크 버튼이 다루는 값만 */
function linkPatch(link: RankingLink): LinkPatch {
  return { title: link.title, url: link.url, thumbnailUrl: link.thumbnailUrl };
}

function errorMessage(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback;
}
