"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import { formatDate } from "@/app/admin/_lib/format";
import type { AdminMeme } from "@/app/admin/memes/_lib/types";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

/** 경고 문서도 사용자에게 보이는 문서라 공개 중에 경고를 덧붙인다. 경고를 걸고 푸는 것은 신고 내역에서 한다 */
const STATUS_LABELS: Record<AdminMeme["status"], string> = {
  public: "공개 중",
  warned: "공개 중 · 경고",
  hidden: "숨김",
};

// 문서 목록과 아래 "선택한 밈". "보기"로 고르고, 숨기거나 숨김을 풀면 현황 숫자까지 다시 받는다(router.refresh).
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
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminMeme | null>(null);
  // 팝업을 열 때마다 늘린다. 팝업의 key로 써서 열 때만 새로 만든다(사유·오류를 처음 상태로).
  // 닫을 때 새로 만들면 열린 <dialog>가 close() 없이 빠져서, 브라우저가 초점을 숨김 버튼으로 돌려주지 못한다
  const [opened, setOpened] = useState(0);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 문서가 목록에서 빠지면(공개 중만 보다가 숨긴 경우) 첫 번째 문서를 보인다
  const selected = memes.content.find((meme) => meme.id === selectedId) ?? memes.content.at(0);

  // "보기"를 눌렀는데 선택한 밈이 화면 밖이면 보이게 옮긴다
  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  function afterChange(meme: AdminMeme) {
    setNotice(`‘${meme.word}’ 문서${meme.status === "hidden" ? "의 숨김을 해제했어요" : "를 숨겼어요"}`);
    startRefresh(() => router.refresh());
  }

  if (!selected) {
    return (
      <div>
        <AdminNotice>{notice}</AdminNotice>
        {empty}
      </div>
    );
  }

  return (
    <>
      <AdminTable
        columns={[
          { label: "단어", width: 18 },
          { label: "원문 URL", width: 27 },
          { label: "의견", width: 10 },
          { label: "등록일", width: 17 },
          { label: "상태", width: 14 },
        ]}
        rows={memes.content.map((meme) => ({
          id: meme.id,
          cells: [
            meme.word,
            meme.sourceUrl,
            meme.interpretationCount,
            formatDate(meme.createdAt),
            <AdminStatus key="status" status={STATUS_LABELS[meme.status]} />,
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
            { label: "등록 의견", value: `${selected.interpretationCount}개` },
            { label: "현재 상태", value: <AdminStatus status={STATUS_LABELS[selected.status]} /> },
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
            // TODO: 관리자가 고칠 수 있는 항목을 정한 뒤 연결
            { label: "수정", disabled: true },
            {
              label: selected.status === "hidden" ? "숨김 해제" : "숨김",
              disabled: refreshing,
              onClick: () => {
                setChanging(selected);
                setOpened((count) => count + 1);
              },
            },
          ]}
        />
      </div>
      <VisibilityModal
        key={opened}
        target={changing}
        api="/api/admin/moderation/memes"
        noun="문서"
        owner="문서를 만든 회원"
        describe={(meme) => ({ id: meme.id, hidden: meme.status === "hidden", name: meme.word })}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
    </>
  );
}
