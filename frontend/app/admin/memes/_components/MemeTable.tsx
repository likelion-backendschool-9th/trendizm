"use client";

import Image from "next/image";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import MemeEditModal from "@/app/admin/memes/_components/MemeEditModal";
import MemeOpinions from "@/app/admin/memes/_components/MemeOpinions";
import editStyles from "@/app/admin/memes/_components/MemeEditModal.module.css";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { formatDate } from "@/app/admin/_lib/format";
import type { AdminMeme } from "@/app/admin/memes/_lib/types";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";
import { lookupHref, thumbnailSrc } from "@/lib/lookupLinks";
import styles from "./MemeTable.module.css";

/** 경고 문서도 사용자에게 보이는 문서라 공개 중에 경고를 덧붙인다. 경고를 걸고 푸는 것은 신고 내역에서 한다 */
const STATUS_LABELS: Record<AdminMeme["status"], string> = {
  public: "공개 중",
  warned: "공개 중 · 경고",
  hidden: "숨김",
};

// 문서 목록과 아래 "선택한 밈". "보기"로 고르고, 숨기거나 숨김을 풀면 현황 숫자까지 다시 받는다(router.refresh).
// AI 판단 보조(#60 4번): AI가 표시한 문서는 상태 칸에 "AI · 사유" 배지가 붙고, 선택하면 AI가 준 이유와 "AI 표시 지우기"가 보인다.
// 숨기면 AI 표시는 백엔드가 확인 처리한다. 문제가 없으면 "AI 표시 지우기"로 확인한다.
// 목록이 비어도 이 컴포넌트가 그린다. 목록의 마지막 문서를 처리해 비었을 때 처리했다는 안내가 남아야 하기 때문이다.
export default function MemeTable({
  memes,
  empty,
}: {
  memes: PageResponse<AdminMeme>;
  /** 목록이 비었을 때 보일 내용 */
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminMeme | null>(null);
  const [editing, setEditing] = useState<AdminMeme | null>(null);
  // 팝업을 열 때마다 늘린다. 팝업의 key로 써서 열 때만 새로 만든다(사유·오류를 처음 상태로).
  // 닫을 때 새로 만들면 열린 <dialog>가 close() 없이 빠져서, 브라우저가 초점을 연 버튼으로 돌려주지 못한다
  const [opened, setOpened] = useState(0);
  const [editOpened, setEditOpened] = useState(0);
  const [notice, setNotice] = useState("");
  /** "AI 표시 지우기"를 보내는 중인 문서 id. 요청 중에 다른 문서를 골라도 그 문서 버튼은 "지우는 중"으로 보이지 않게 id로 둔다 */
  const [clearingAiId, setClearingAiId] = useState<number | null>(null);
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 문서가 목록에서 빠지면(공개 중만 보다가 숨긴 경우) 첫 번째 문서를 보인다
  const selected = memes.content.find((meme) => meme.id === selectedId) ?? memes.content.at(0);
  const armFocus = useRefreshFocus(refreshing, selected?.id, actionRef, titleRef, emptyRef);

  // "보기"를 눌렀는데 선택한 밈이 화면 밖이면 보이게 옮긴다
  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  function afterChange(meme: AdminMeme) {
    setNotice(`‘${meme.word}’ 문서${meme.status === "hidden" ? "의 숨김을 해제했어요" : "를 숨겼어요"}`);
    armFocus(meme.id);
    startRefresh(() => router.refresh());
  }

  async function clearAi(meme: AdminMeme) {
    setClearingAiId(meme.id);
    try {
      await apiFetch(`/api/admin/memes/${meme.id}/ai-check`, { method: "PUT" });
      setNotice(`‘${meme.word}’ 문서의 AI 표시를 지웠어요`);
      startRefresh(() => router.refresh());
    } catch (error) {
      setNotice(error instanceof ApiError ? error.message : "AI 표시를 지우지 못했어요. 잠시 후 다시 시도해 주세요.");
      // 404: 그사이 다시 검토해 표시가 풀렸거나 작성자가 문서를 지웠다. 다시 받아 남은 배지·"AI 판단"·현황 숫자를 맞춘다
      if (error instanceof ApiError && error.status === 404) {
        startRefresh(() => router.refresh());
      }
    } finally {
      setClearingAiId(null);
    }
  }

  // 빈 목록일 때도 같은 자리(바깥 Fragment의 자식, key로 맞춤)에 그린다. 고치던 문서가 지워져 목록이 비어도
  // 팝업이 새로 만들어지거나 close() 없이 사라지지 않아 "문서가 지워져…" 안내와 초점이 남는다.
  // 그때는 [수정] 버튼도 없어지므로, 닫으면 빈 목록 안내로 초점을 옮긴다
  const editModal = (
    <MemeEditModal
      // 숨김 팝업(key={`visibility-${opened}`})과 형제라 숫자만 쓰면 key가 겹친다. 앞에 이름을 붙인다
      key={`edit-${editOpened}`}
      meme={editing}
      onClose={() => {
        setEditing(null);
        if (!selected) setTimeout(() => emptyRef.current?.focus(), 0);
      }}
      onRefresh={() => startRefresh(() => router.refresh())}
    />
  );

  if (!selected) {
    return (
      <>
        <div>
          <AdminNotice>{notice}</AdminNotice>
          <div ref={emptyRef} tabIndex={-1}>
            {empty}
          </div>
        </div>
        {editModal}
      </>
    );
  }

  return (
    <>
      <AdminTable
        columns={[
          { label: "단어", width: 18 },
          { label: "원문 URL", width: 24 },
          { label: "의견", width: 8 },
          { label: "등록일", width: 14 },
          // 상태 뒤에 AI 표시 배지(예: AI · 혐오·비하)가 붙을 수 있어 넉넉히 둔다
          { label: "상태", width: 22 },
        ]}
        rows={memes.content.map((meme) => ({
          id: meme.id,
          cells: [
            meme.word,
            meme.sourceUrl,
            meme.interpretationCount,
            formatDate(meme.createdAt),
            <span key="status" className={styles.status}>
              <AdminStatus status={STATUS_LABELS[meme.status]} />
              {meme.ai && <span className="badge badge-ai">AI · {meme.ai.reasonLabel}</span>}
            </span>,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(memes.page)} totalPages={memes.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        <AdminDetail
          title={`선택한 밈 · ${selected.word}`}
          titleRef={titleRef}
          rows={[
            {
              label: "원문 URL",
              // 사용자가 등록한 주소라 http(s)일 때만 연다
              value: /^https?:\/\//i.test(selected.sourceUrl) ? (
                <a href={selected.sourceUrl} target="_blank" rel="noopener noreferrer">
                  {selected.sourceUrl} <Icon name="external" size={12} />
                </a>
              ) : (
                selected.sourceUrl
              ),
            },
            { label: "출처 제목", value: selected.title ?? "제목 없음" },
            {
              label: "썸네일",
              value: selected.thumbnail ? (
                <Image
                  src={thumbnailSrc(selected.thumbnail)}
                  alt=""
                  width={72}
                  height={72}
                  unoptimized
                  className={editStyles.thumb}
                />
              ) : (
                "썸네일 없음"
              ),
            },
            { label: "등록 의견", value: `${selected.interpretationCount}개` },
            { label: "현재 상태", value: <AdminStatus status={STATUS_LABELS[selected.status]} /> },
            // AI가 표시한 문서면 사유와 AI가 준 이유를 보인다. AI는 표시만 하고, 숨김·경고는 관리자가 정한다
            ...(selected.ai
              ? [
                  {
                    label: "AI 판단",
                    value: `${selected.ai.reasonLabel}${selected.ai.explanation ? ` · ${selected.ai.explanation}` : ""}`,
                  },
                ]
              : []),
            // 숨긴 문서는 사용자 화면에서 보이지 않아 "상세 보기"를 끈다. 왜 꺼졌는지 알린다
            ...(selected.status === "hidden"
              ? [{ label: "사용자 화면", value: "숨긴 문서는 사용자 화면에서 볼 수 없어요. 숨김을 풀면 열 수 있어요." }]
              : []),
          ]}
          actions={[
            // 사용자 화면의 그 문서를 새 탭으로 연다(관리자 화면은 그대로 남는다). 경고 문서는 사용자처럼 경고 안내를 거친다.
            // 숨긴 뒤 목록을 다시 받는 동안(refreshing)은 상태가 예전 값이라 끈다. 그때 열면 숨긴 문서 대신 다른 문서가 열린다
            {
              label: "상세 보기",
              disabled: refreshing || selected.status === "hidden",
              onClick: () =>
                window.open(lookupHref(selected.word, { meme: selected.id }), "_blank", "noopener,noreferrer"),
            },
            // 목록을 다시 받는 동안에도 끄지 않는다. 끄면 수정 팝업을 닫을 때 초점이 body로 빠진다
            {
              label: "수정",
              onClick: () => {
                setEditing(selected);
                setEditOpened((count) => count + 1);
              },
            },
            // AI 표시는 있는 문서에만. 문제가 없다고 확인하면 AI 확인 필요에서 빠진다
            ...(selected.ai
              ? [
                  {
                    label: clearingAiId === selected.id ? "지우는 중..." : "AI 표시 지우기",
                    disabled: refreshing || clearingAiId !== null,
                    onClick: () => void clearAi(selected),
                  },
                ]
              : []),
            {
              label: selected.status === "hidden" ? "숨김 해제" : "숨김",
              disabled: refreshing,
              buttonRef: actionRef,
              onClick: () => {
                setChanging(selected);
                setOpened((count) => count + 1);
              },
            },
          ]}
        />
        <MemeOpinions
          meme={selected}
          onChanged={(message) => {
            setNotice(message);
            startRefresh(() => router.refresh());
          }}
        />
      </div>
      <VisibilityModal
        key={`visibility-${opened}`}
        target={changing}
        api="/api/admin/moderation/memes"
        noun="문서"
        owner="문서를 만든 회원"
        describe={(meme) => ({ id: meme.id, hidden: meme.status === "hidden", name: meme.word })}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
      {editModal}
    </>
  );
}
