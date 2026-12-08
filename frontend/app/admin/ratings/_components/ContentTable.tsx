"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { formatCount } from "@/app/admin/_lib/format";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import { VISIBILITY_LABELS, type AdminRatingContent } from "@/app/admin/ratings/_lib/types";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

// 콘텐츠 목록과 아래 "선택한 콘텐츠". "보기"로 고르고, 숨기거나 숨김을 풀면 순위까지 다시 받는다(router.refresh).
// 목록이 비어도 이 컴포넌트가 그린다. 목록의 마지막 콘텐츠를 처리해 비었을 때 처리했다는 안내가 남아야 하기 때문이다.
export default function ContentTable({
  contents,
  empty,
}: {
  contents: PageResponse<AdminRatingContent>;
  /** 목록이 비었을 때 보일 내용 */
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  const armFocus = useRefreshFocus(refreshing, contents.content, actionRef, titleRef, emptyRef);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminRatingContent | null>(null);
  // 팝업을 열 때마다 늘린다. 팝업의 key로 써서 열 때만 새로 만든다(오류를 처음 상태로).
  // 닫을 때 새로 만들면 열린 <dialog>가 close() 없이 빠져서, 브라우저가 초점을 숨김 버튼으로 돌려주지 못한다
  const [opened, setOpened] = useState(0);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 콘텐츠가 목록에서 빠지면(공개만 보다가 숨긴 경우) 첫 번째 콘텐츠를 보인다
  const selected = contents.content.find((content) => content.id === selectedId) ?? contents.content.at(0);

  // "보기"를 눌렀는데 선택한 콘텐츠가 화면 밖이면 보이게 옮긴다
  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  function afterChange(content: AdminRatingContent) {
    setNotice(`‘${content.title}’ 콘텐츠${content.visibility === "hidden" ? "의 숨김을 해제했어요" : "를 숨겼어요"}`);
    armFocus(content.id);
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

  const hidden = selected.visibility === "hidden";

  return (
    <>
      <AdminTable
        columns={[
          { label: "콘텐츠", width: 21 },
          { label: "분류", width: 14 },
          { label: "좋아요", width: 10 },
          { label: "싫어요", width: 10 },
          { label: "신고", width: 10 },
          { label: "상태", width: 16 },
        ]}
        rows={contents.content.map((content) => ({
          id: content.id,
          cells: [
            content.title,
            `${content.categoryLabel} · ${content.subcategoryLabel}`,
            formatCount(content.likeCount),
            formatCount(content.dislikeCount),
            formatCount(content.openAccuseCount),
            <AdminStatus key="status" status={VISIBILITY_LABELS[content.visibility]} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(contents.page)} totalPages={contents.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        <AdminDetail
          title={`선택한 콘텐츠 · ${selected.title}`}
          titleRef={titleRef}
          rows={[
            { label: "분류", value: `${selected.categoryLabel} / ${selected.subcategoryLabel}` },
            { label: "진행 상태", value: selected.statusLabel },
            {
              label: "호불호",
              value: `좋아요 ${formatCount(selected.likeCount)} · 싫어요 ${formatCount(selected.dislikeCount)} · 신고 ${formatCount(selected.openAccuseCount)}건`,
            },
            { label: "현재 상태", value: <AdminStatus status={VISIBILITY_LABELS[selected.visibility]} /> },
          ]}
          actions={[
            {
              label: "상세 보기",
              // 숨긴 콘텐츠는 사용자 화면에서 열리지 않는다. 관리자 화면은 그대로 두고 새 탭으로 연다
              disabled: hidden,
              onClick: () => window.open(`/rating/${selected.id}/like`, "_blank", "noopener"),
            },
            // 콘텐츠 편집·등록은 #168 범위가 아니라 다음 이슈에서 만든다
            { label: "콘텐츠 편집", disabled: true },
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
        api="/api/admin/ratings/contents"
        noun="콘텐츠"
        // 관리자가 등록한 콘텐츠라 알릴 작성자가 없어 사유를 받지 않는다(owner 없음)
        hideHint="사용자 화면의 목록과 상세에서 보이지 않게 돼요. 후기 신고는 신고 내역에서 따로 처리해요."
        describe={(content) => ({ id: content.id, hidden: content.visibility === "hidden", name: content.title })}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
    </>
  );
}
