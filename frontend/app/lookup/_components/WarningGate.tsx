"use client";

import { useRouter } from "next/navigation";
import { useState, type ReactNode } from "react";
import Modal from "@/components/Modal";

// 관리자가 경고한 단어(warned)의 내용을 보이기 전에 확인을 받는다.
// 알려 주기만 하고 막지는 않는다: [확인]이면 바로 내용을 보이고, [아니오]·닫기면 이전 화면으로 돌아간다.

/** 이 탭에서 확인한 단어. 목록과 의견 상세를 오갈 때 다시 묻지 않는다(새로고침하면 다시 묻는다) */
const confirmedWords = new Set<string>();

export default function WarningGate({ word, children }: { word: string; children: ReactNode }) {
  const router = useRouter();
  const [confirmed, setConfirmed] = useState(() => confirmedWords.has(word));
  const [asking, setAsking] = useState(true);

  if (confirmed) {
    return children;
  }

  function confirm() {
    confirmedWords.add(word);
    setConfirmed(true);
  }

  function leave() {
    // 모달은 닫힐 때도 onClose를 부른다. 두 번 뒤로 가지 않게 처음 한 번만 처리한다
    if (!asking) return;
    setAsking(false);
    if (window.history.length > 1) {
      router.back();
    } else {
      router.push("/lookup");
    }
  }

  return (
    <>
      {/* 모달 뒤에 보이는 화면. [아니오]로 나갔다가 다시 돌아오면 여기서 내용을 열 수 있다 */}
      <div className="empty">
        <p className="empty-title">비윤리적인 내용이 포함되어 있는 단어입니다</p>
        <button type="button" className="btn btn-secondary" onClick={confirm}>
          확인하고 보기
        </button>
      </div>
      <Modal
        open={asking}
        onClose={leave}
        title="주의가 필요한 단어"
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={leave}>
              아니오
            </button>
            <button type="button" className="btn btn-primary" onClick={confirm}>
              확인
            </button>
          </>
        }
      >
        비윤리적인 내용이 포함되어 있는 단어입니다. 확인하시겠습니까?
      </Modal>
    </>
  );
}
