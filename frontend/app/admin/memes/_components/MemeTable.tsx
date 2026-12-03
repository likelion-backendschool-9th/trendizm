"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition } from "react";
import { AdminDetail, AdminStatus, AdminTable } from "@/app/admin/_components/AdminParts";
import styles from "@/app/admin/memes/_components/Memes.module.css";
import VisibilityModal from "@/app/admin/memes/_components/VisibilityModal";
import type { AdminMeme } from "@/app/admin/memes/_lib/types";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

const statusLabel = (meme: AdminMeme) => (meme.status === "hidden" ? "숨김" : "공개 중");
const formatDate = (value: string) => value.slice(0, 10).replaceAll("-", ".");

// 문서 목록과 아래 "선택한 밈". "보기"로 고르고, 숨기거나 숨김을 풀면 현황 숫자까지 다시 받는다(router.refresh).
export default function MemeTable({ memes }: { memes: PageResponse<AdminMeme> }) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminMeme | null>(null);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 문서가 목록에서 빠지면(공개 중만 보다가 숨긴 경우) 첫 번째 문서를 보인다
  const selected = memes.content.find((meme) => meme.id === selectedId) ?? memes.content[0];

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
            <AdminStatus key="status" status={statusLabel(meme)} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(memes.page)} totalPages={memes.totalPages} />
      <div ref={detailRef}>
        <p role="status" className={styles.notice}>
          {notice}
        </p>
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
            { label: "현재 상태", value: <AdminStatus status={statusLabel(selected)} /> },
          ]}
          actions={[
            // TODO: 밈 결과 화면이 API에 연결되면 그 문서로 보낸다
            { label: "상세 보기", disabled: true },
            // TODO: 관리자가 고칠 수 있는 항목을 정한 뒤 연결
            { label: "수정", disabled: true },
            {
              label: selected.status === "hidden" ? "숨김 해제" : "숨김",
              disabled: refreshing,
              onClick: () => setChanging(selected),
            },
          ]}
        />
      </div>
      <VisibilityModal
        // 문서마다 사유·오류를 처음 상태로 되돌린다
        key={changing?.id ?? "closed"}
        meme={changing}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
    </>
  );
}
