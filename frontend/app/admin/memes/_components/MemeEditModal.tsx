"use client";

import Image from "next/image";
import { useId, useState } from "react";
import styles from "@/app/admin/memes/_components/MemeEditModal.module.css";
import type { AdminMeme, AdminMemeThumbnailRefresh } from "@/app/admin/memes/_lib/types";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { thumbnailSrc } from "@/lib/lookupLinks";

const NOT_FOUND = "문서가 지워져 고칠 수 없어요";
const NOT_FOUND_IMAGE = "출처에서 이미지를 찾지 못했어요. 기존 썸네일은 그대로예요";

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
  const [current, setCurrent] = useState(meme);
  const [title, setTitle] = useState(meme?.title ?? "");
  const [pending, setPending] = useState<"save" | "refresh" | "remove" | null>(null);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [gone, setGone] = useState(false);
  const busy = pending !== null;
  const locked = busy || gone;

  function apply(next: AdminMeme, message: string) {
    setCurrent(next);
    setTitle(next.title ?? "");
    setNotice(message);
    setError(null);
    setConfirmingRemove(false);
    onRefresh();
  }

  function fail(caught: unknown) {
    if (caught instanceof ApiError && caught.status === 404) {
      setGone(true);
      setError(NOT_FOUND);
      setNotice("");
      setConfirmingRemove(false);
      onRefresh();
      return;
    }
    setNotice("");
    setError(caught instanceof ApiError ? caught.message : "처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
  }

  async function saveTitle() {
    if (current === null || locked || title === (current.title ?? "")) return;
    setPending("save");
    setError(null);
    try {
      const next = await apiFetch<AdminMeme>(`/api/admin/memes/${current.id}`, {
        method: "PATCH",
        body: { title },
      });
      apply(next, next.title === null ? "제목을 지웠어요" : "출처 제목을 저장했어요");
    } catch (caught) {
      fail(caught);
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
      apply(result.meme, result.found ? "썸네일을 다시 받았어요" : NOT_FOUND_IMAGE);
    } catch (caught) {
      fail(caught);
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
      apply(next, "썸네일을 지웠어요");
    } catch (caught) {
      fail(caught);
    } finally {
      setPending(null);
    }
  }

  const shown = current;
  const saveDisabled = locked || confirmingRemove || shown === null || title === (shown.title ?? "");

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
                maxLength={255}
                value={title}
                disabled={locked}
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
            <div className={styles.thumbActions}>
              <button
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
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={locked}
                    onClick={() => setConfirmingRemove(false)}
                  >
                    취소
                  </button>
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    disabled={locked}
                    onClick={() => void removeThumbnail()}
                  >
                    지우기
                  </button>
                </>
              ) : (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={locked || shown.thumbnail === null}
                  onClick={() => {
                    setConfirmingRemove(true);
                    setError(null);
                  }}
                >
                  지우기
                </button>
              )}
            </div>
            {confirmingRemove && <p>이 썸네일을 지울까요?</p>}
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
