"use client";

import { useState } from "react";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 상세 화면의 "저장" 버튼(#229). 누르면 저장하고, 저장한 상태에서 누르면 해제한다. 저장한 글은 마이페이지 > 저장한 콘텐츠에 모인다.
// path는 그 콘텐츠의 저장 주소다. 예: /api/items/42/saved, /api/ratings/7/saved, /api/lookup/memes/3/saved
// 저장(PUT)·해제(DELETE) 모두 { saved }를 돌려준다. 로그인하지 않았으면 apiFetch가 로그인 화면으로 보낸다.
// 상태는 글자("저장"/"저장됨")와 아이콘으로 알린다. aria-pressed를 함께 쓰면 스크린리더가 "저장됨, 눌림"처럼 겹쳐 읽어서 쓰지 않는다.
// saved는 서버에서 그릴 때 받은 저장 여부다(GET path, fetchAsViewer). 재발급 뒤 다시 그려 값이 바뀌면 그 값을 따른다.
//
// 모양은 그 화면에 맞춰 className으로 넘긴다. 기본은 b 묶음(b-btn), 기본 묶음 화면(밈 검색 등)은 "action".
//
// 예: <SaveButton path={`/api/items/${id}/saved`} saved={saveStatus.saved} />
//     <SaveButton path={`/api/lookup/memes/${meme.id}/saved`} saved={saved} className="action" />

type SaveButtonProps = {
  path: string;
  saved: boolean;
  className?: string;
};

type SaveStatus = { saved: boolean };

export default function SaveButton({ path, saved, className = "b-btn b-btn-ghost b-btn-sm" }: SaveButtonProps) {
  /** 이 화면에서 누른 결과. 누르기 전에는 null이라 처음 상태를 보인다 */
  const [savedHere, setSavedHere] = useState<boolean | null>(null);
  const [pending, setPending] = useState(false);
  const [toast, showToast] = useBToast();
  const current = savedHere ?? saved;

  async function toggle() {
    setPending(true);
    try {
      const result = await apiFetch<SaveStatus>(path, { method: current ? "DELETE" : "PUT" });
      setSavedHere(result.saved);
      showToast(result.saved ? "저장했어요. 마이페이지에서 볼 수 있어요" : "저장을 해제했어요");
    } catch (error) {
      // 로그인하지 않았으면 apiFetch가 로그인 화면으로 보내는 중이라 안내를 띄우지 않는다
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      showToast(
        error instanceof ApiError && error.status === 404
          ? "볼 수 없는 글이라 저장하지 못했어요"
          : "저장하지 못했어요. 잠시 후 다시 시도해 주세요",
      );
    } finally {
      setPending(false);
    }
  }

  return (
    <>
      <button type="button" className={className} disabled={pending} onClick={toggle}>
        <Icon name={current ? "bookmark-fill" : "bookmark"} size={16} />
        {current ? "저장됨" : "저장"}
      </button>
      {toast}
    </>
  );
}
