"use client";

import Image from "next/image";
import { useEffect, useId, useRef, useState } from "react";
import styles from "@/app/admin/memes/_components/MemeEditModal.module.css";
import type { AdminMeme, AdminMemeThumbnailRefresh } from "@/app/admin/memes/_lib/types";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { thumbnailSrc } from "@/lib/lookupLinks";

const NOT_FOUND = "문서가 지워져 고칠 수 없어요";
const NOT_FOUND_IMAGE = "출처에서 이미지를 찾지 못했어요. 기존 썸네일은 그대로예요";

/** 처리가 끝난 뒤(또는 확인 단계를 열고 닫을 때) 키보드 초점을 둘 곳. 요청 중에는 누른 버튼이 꺼져 초점이 빠지므로 돌려준다 */
type FocusTarget = "input" | "refresh" | "remove" | "cancel" | "close";

type MemeEditModalProps = {
  /** 고친 문서. null이면 닫혀 있다. 열 때 key로 새로 만들어서 입력·안내를 처음 상태로 둔다 */
  meme: AdminMeme | null;
  onClose: () => void;
  /** 성공하거나 문서가 없어졌으면 목록을 다시 받는다. 팝업은 닫지 않는다 */
  onRefresh: () => void;
};

// 출처 제목과 썸네일을 고치는 팝업. 처리해도 닫지 않고, 안내와 오류는 팝업 안에 둔다.
// 닫을 때(닫기·Esc)는 <dialog>의 close()가 초점을 [수정] 버튼으로 돌려준다.
// 팝업을 닫을 때 key를 바꾸거나 지우면 close() 없이 사라져 초점이 돌아오지 않는다.
export default function MemeEditModal({ meme, onClose, onRefresh }: MemeEditModalProps) {
  const titleId = useId();
  const formId = useId();
  const confirmId = useId();
  const [current, setCurrent] = useState(meme);
  const [title, setTitle] = useState(meme?.title ?? "");
  const [pending, setPending] = useState<"save" | "refresh" | "remove" | null>(null);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [gone, setGone] = useState(false);
  // 다음 렌더 뒤에 옮길 곳. 상태로 두면 effect 안에서 다시 비워야 해서 ref로 둔다
  const focusTarget = useRef<FocusTarget | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const refreshRef = useRef<HTMLButtonElement>(null);
  const removeRef = useRef<HTMLButtonElement>(null);
  const cancelRef = useRef<HTMLButtonElement>(null);
  const busy = pending !== null;
  const locked = busy || gone;

  // 버튼이 다시 켜진 뒤에 옮긴다. 문서가 지워졌으면 모두 꺼지므로 팝업의 닫기 버튼으로 옮긴다
  // 옮길 곳을 정한 처리는 모두 상태도 바꿔 다시 그려지므로, 그린 뒤마다 확인한다
  useEffect(() => {
    const target = focusTarget.current;
    if (target === null || busy) return;
    focusTarget.current = null;
    const node =
      target === "close"
        ? inputRef.current?.closest("dialog")?.querySelector<HTMLButtonElement>('button[aria-label="닫기"]')
        : { input: inputRef, refresh: refreshRef, remove: removeRef, cancel: cancelRef }[target].current;
    node?.focus();
  });

  function apply(next: AdminMeme, message: string, focus: FocusTarget) {
    setCurrent(next);
    setTitle(next.title ?? "");
    setNotice(message);
    setError(null);
    setConfirmingRemove(false);
    focusTarget.current = focus;
    onRefresh();
  }

  function fail(caught: unknown, focus: FocusTarget) {
    if (caught instanceof ApiError && caught.status === 404) {
      setGone(true);
      setError(NOT_FOUND);
      setNotice("");
      setConfirmingRemove(false);
      focusTarget.current = "close";
      onRefresh();
      return;
    }
    setNotice("");
    // 제목 400(제어 문자, 255자 초과 등)은 공통 문구 대신 그 칸의 오류 문구를 먼저 보인다
    setError(
      caught instanceof ApiError
        ? (caught.fieldMessage("title") ?? caught.message)
        : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.",
    );
    focusTarget.current = focus;
  }

  async function saveTitle() {
    if (current === null || locked || title.trim() === (current.title ?? "")) return;
    setPending("save");
    setError(null);
    try {
      const next = await apiFetch<AdminMeme>(`/api/admin/memes/${current.id}`, {
        method: "PATCH",
        body: { title },
      });
      // 원래 제목이 없던 문서에 공백만 넣으면 그대로 제목 없음이다. 지운 것이 아니므로 저장했다고만 알린다
      apply(next, next.title === null && current.title !== null ? "제목을 지웠어요" : "출처 제목을 저장했어요", "input");
    } catch (caught) {
      fail(caught, "input");
    } finally {
      setPending(null);
    }
  }

  async function refreshThumbnail() {
    if (current === null || locked) return;
    setPending("refresh");
    setError(null);
    setConfirmingRemove(false);
    try {
      const result = await apiFetch<AdminMemeThumbnailRefresh>(`/api/admin/memes/${current.id}/thumbnail/refresh`, {
        method: "POST",
      });
      apply(result.meme, result.found ? "썸네일을 다시 받았어요" : NOT_FOUND_IMAGE, "refresh");
    } catch (caught) {
      fail(caught, "refresh");
    } finally {
      setPending(null);
    }
  }

  async function removeThumbnail() {
    if (current === null || locked || current.thumbnail === null) return;
    setPending("remove");
    setError(null);
    try {
      const next = await apiFetch<AdminMeme>(`/api/admin/memes/${current.id}/thumbnail`, { method: "DELETE" });
      // 지운 뒤에는 [지우기]가 꺼지므로 [다시 받기]로 옮긴다
      apply(next, "썸네일을 지웠어요", "refresh");
    } catch (caught) {
      fail(caught, "cancel");
    } finally {
      setPending(null);
    }
  }

  const shown = current;
  // 앞뒤 공백만 다르면 바뀐 것이 없다(백엔드도 앞뒤 공백을 지운다). 제목이 없던 문서에 공백만 넣은 경우도 끈다
  const saveDisabled = locked || confirmingRemove || shown === null || title.trim() === (shown.title ?? "");

  return (
    <Modal
      open={meme !== null && shown !== null}
      onClose={onClose}
      busy={busy}
      title={shown ? `‘${shown.word}’ 문서 수정` : ""}
      actions={
        shown ? (
          <button type="submit" form={formId} className="btn btn-primary" disabled={saveDisabled}>
            저장
          </button>
        ) : undefined
      }
    >
      {shown && (
        <>
          <p role="status" className={styles.notice}>
            {notice}
          </p>
          <form
            id={formId}
            onSubmit={(event) => {
              event.preventDefault();
              void saveTitle();
            }}
          >
            <div className="field">
              <label htmlFor={titleId} className="field-label">
                출처 제목
              </label>
              <input
                id={titleId}
                className="input"
                ref={inputRef}
                maxLength={255}
                value={title}
                // 요청 중에는 readOnly로 둔다. disabled로 끄면 Enter로 저장한 뒤 초점이 빠진다
                readOnly={busy}
                disabled={gone}
                onChange={(event) => setTitle(event.target.value)}
              />
              <p className="field-hint">지금 제목: {shown.title ?? "제목 없음"}</p>
            </div>
          </form>
          <div className={styles.thumbBlock}>
            <p className="field-label">썸네일</p>
            {shown.thumbnail ? (
              <Image
                src={thumbnailSrc(shown.thumbnail)}
                alt=""
                width={72}
                height={72}
                unoptimized
                className={styles.thumb}
              />
            ) : (
              <p>썸네일 없음</p>
            )}
            {/* 질문을 버튼보다 먼저 읽도록 위에 둔다. 확인 단계에서 초점이 가는 [취소]·[지우기]가 이 문구를 함께 읽는다 */}
            {confirmingRemove && <p id={confirmId}>이 썸네일을 지울까요?</p>}
            <div className={styles.thumbActions}>
              <button
                ref={refreshRef}
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={locked || confirmingRemove}
                onClick={() => void refreshThumbnail()}
              >
                {pending === "refresh" ? "받는 중..." : "다시 받기"}
              </button>
              {confirmingRemove ? (
                <>
                  <button
                    ref={cancelRef}
                    type="button"
                    aria-describedby={confirmId}
                    className="btn btn-secondary btn-sm"
                    disabled={locked}
                    onClick={() => {
                      setConfirmingRemove(false);
                      focusTarget.current = "remove";
                    }}
                  >
                    취소
                  </button>
                  <button
                    type="button"
                    aria-describedby={confirmId}
                    className="btn btn-danger btn-sm"
                    disabled={locked}
                    onClick={() => void removeThumbnail()}
                  >
                    지우기
                  </button>
                </>
              ) : (
                <button
                  ref={removeRef}
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={locked || shown.thumbnail === null}
                  onClick={() => {
                    setConfirmingRemove(true);
                    setError(null);
                    // 되돌릴 수 없는 동작이라, 확인 단계에서는 안전한 [취소]에 초점을 둔다
                    focusTarget.current = "cancel";
                  }}
                >
                  지우기
                </button>
              )}
            </div>
          </div>
          {error && (
            <p role="alert" className="field-error">
              {error}
            </p>
          )}
        </>
      )}
    </Modal>
  );
}
