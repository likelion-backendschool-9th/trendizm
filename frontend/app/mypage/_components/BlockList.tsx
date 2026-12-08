"use client";

import { useEffect, useState } from "react";
import styles from "@/app/mypage/_components/BlockList.module.css";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";

// 트렌드 아이템에서 차단한 회원 목록(GET /api/items/blocks)과 차단 해제(DELETE /api/items/blocks/{id}).
// 회원 id는 받지 않고 차단 번호(id)로 푼다. 풀면 그 회원의 질문 글·추천·댓글이 다시 보인다.
// [차단 해제]를 누르면 확인 팝업이 한 번 뜨고, 확인을 눌러야 푼다. 취소하면 아무것도 바뀌지 않는다.

type ItemBlock = { id: number; nickname: string; blockedAt: string };

export default function BlockList() {
  const [blocks, setBlocks] = useState<ItemBlock[] | null>(null);
  const [failed, setFailed] = useState(false);
  /** 해제할지 묻는 중인 차단. null이면 팝업이 닫혀 있다 */
  const [confirming, setConfirming] = useState<ItemBlock | null>(null);
  const [unblocking, setUnblocking] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<ItemBlock[]>("/api/items/blocks").then(
      (loaded) => {
        if (active) setBlocks(loaded);
      },
      () => {
        if (active) setFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, []);

  function closeConfirm() {
    if (unblocking) return;
    setConfirming(null);
    setError(null);
  }

  async function unblock() {
    if (!confirming) return;
    setUnblocking(true);
    setError(null);
    try {
      await apiFetch(`/api/items/blocks/${confirming.id}`, { method: "DELETE" });
      const removed = confirming.id;
      setBlocks((current) => current?.filter((item) => item.id !== removed) ?? null);
      setConfirming(null);
    } catch {
      setError("차단을 풀지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setUnblocking(false);
    }
  }

  if (failed) {
    return <p className={`card ${styles.state}`}>차단한 회원을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (blocks === null) {
    return (
      <p className={`card ${styles.state}`} aria-busy="true">
        불러오는 중...
      </p>
    );
  }
  if (blocks.length === 0) {
    return <p className={`card ${styles.state}`}>차단한 회원이 없어요. 트렌드 아이템의 글·댓글·추천에서 차단할 수 있어요.</p>;
  }
  return (
    <>
      <ul className={`card list-divided ${styles.list}`}>
        {blocks.map((block) => (
          <li key={block.id} className={styles.row}>
            <div>
              <p className={styles.name}>{block.nickname}</p>
              <p className={`num ${styles.date}`}>{block.blockedAt.split("T")[0].replaceAll("-", ".")} 차단</p>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setConfirming(block)}>
              차단 해제
            </button>
          </li>
        ))}
      </ul>
      <Modal
        open={confirming !== null}
        onClose={closeConfirm}
        busy={unblocking}
        title="차단을 해제하시겠습니까?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={closeConfirm} disabled={unblocking}>
              취소
            </button>
            <button type="button" className="btn btn-primary" onClick={unblock} disabled={unblocking}>
              {unblocking ? "해제 중..." : "확인"}
            </button>
          </>
        }
      >
        {confirming?.nickname} 님의 질문 글·추천 아이템·댓글이 다시 보여요.
        {error && (
          <p role="alert" className={styles.error}>
            {error}
          </p>
        )}
      </Modal>
    </>
  );
}
