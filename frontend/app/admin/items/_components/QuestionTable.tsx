"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import { formatCount, formatDate } from "@/app/admin/_lib/format";
import styles from "@/app/admin/items/_components/Items.module.css";
import { STATUS_LABELS, type AdminItemQuestion } from "@/app/admin/items/_lib/types";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

// 질문 글 목록과 아래 "선택한 게시글". "보기"로 고르고, 숨기거나 숨김을 풀면 현황 숫자까지 다시 받는다(router.refresh).
// 목록이 비어도 이 컴포넌트가 그린다. 목록의 마지막 글을 처리해 비었을 때 처리했다는 안내가 남아야 하기 때문이다.
export default function QuestionTable({
  questions,
  empty,
}: {
  questions: PageResponse<AdminItemQuestion>;
  /** 목록이 비었을 때 보일 내용 */
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  const armFocus = useRefreshFocus(refreshing, questions.content, actionRef, titleRef, emptyRef);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminItemQuestion | null>(null);
  // 팝업을 열 때마다 늘린다. 팝업의 key로 써서 열 때만 새로 만든다(사유·오류를 처음 상태로).
  // 닫을 때 새로 만들면 열린 <dialog>가 close() 없이 빠져서, 브라우저가 초점을 숨김 버튼으로 돌려주지 못한다
  const [opened, setOpened] = useState(0);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 글이 목록에서 빠지면(게시 중만 보다가 숨긴 경우) 첫 번째 글을 보인다
  const selected = questions.content.find((question) => question.id === selectedId) ?? questions.content.at(0);

  // "보기"를 눌렀는데 선택한 글이 화면 밖이면 보이게 옮긴다
  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  function afterChange(question: AdminItemQuestion) {
    setNotice(`‘${question.title}’ 글${question.status === "hidden" ? "의 숨김을 해제했어요" : "을 숨겼어요"}`);
    armFocus(question.id);
    startRefresh(() => router.refresh());
  }

  if (!selected) {
    return (
      <div>
        <AdminNotice>{notice}</AdminNotice>
        <div ref={emptyRef} tabIndex={-1}>
          {empty}
        </div>
      </div>
    );
  }

  const hidden = selected.status === "hidden";

  return (
    <>
      <AdminTable
        columns={[
          { label: "게시글", width: 29 },
          { label: "카테고리", width: 15 },
          { label: "작성자", width: 15 },
          { label: "신고", width: 10 },
          { label: "상태", width: 18 },
        ]}
        rows={questions.content.map((question) => ({
          id: question.id,
          cells: [
            question.title,
            `${question.categoryLabel} · ${question.subcategoryLabel}`,
            question.authorNickname,
            formatCount(question.openAccuseCount),
            <AdminStatus key="status" status={STATUS_LABELS[question.status]} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(questions.page)} totalPages={questions.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        <AdminDetail
          title={`선택한 게시글 · ${selected.title}`}
          titleRef={titleRef}
          rows={[
            // 여러 줄 글이라 줄바꿈을 살리고, 띄어쓰기 없는 긴 주소는 칸 안에서 접는다(신고 내역·회원 관리와 같다)
            { label: "본문", value: <span className={styles.preview}>{selected.contentPreview}</span> },
            {
              label: "반응",
              value: `추천 ${formatCount(selected.recommendationCount)}개 · 댓글 ${formatCount(selected.commentCount)}개 · 조회 ${formatCount(selected.viewCount)}`,
            },
            { label: "처리 대기 신고", value: `${formatCount(selected.openAccuseCount)}건` },
            { label: "작성일", value: formatDate(selected.createdAt) },
            { label: "현재 상태", value: <AdminStatus status={STATUS_LABELS[selected.status]} /> },
          ]}
          actions={[
            {
              label: "상세 보기",
              // 숨긴 글은 사용자 화면에서 열리지 않는다. 관리자 화면은 그대로 두고 새 탭으로 연다
              disabled: hidden,
              onClick: () => window.open(`/item/${selected.id}`, "_blank", "noopener"),
            },
            {
              label: hidden ? "숨김 해제" : "숨김",
              disabled: refreshing,
              buttonRef: actionRef,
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
        api="/api/admin/moderation/item-questions"
        noun="글"
        owner="글쓴이"
        describe={(question) => ({ id: question.id, hidden: question.status === "hidden", name: question.title })}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
    </>
  );
}
