"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminNotice, AdminStatus, AdminTable } from "@/app/admin/_components/AdminParts";
import { formatCount, formatDate } from "@/app/admin/_lib/format";
import MemberDetail from "@/app/admin/members/_components/MemberDetail";
import SanctionModal from "@/app/admin/members/_components/SanctionModal";
import type { AdminMember } from "@/app/admin/members/_lib/types";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

// 회원 목록과 아래 "선택한 회원". "보기"로 고르고, 상태를 저장하면 현황 숫자까지 다시 받는다(router.refresh).
// 목록이 비어도 이 컴포넌트가 그린다. 목록의 마지막 회원을 처리해 비었을 때 처리했다는 안내가 남아야 하기 때문이다.
export default function MemberTable({
  members,
  empty,
}: {
  members: PageResponse<AdminMember>;
  /** 목록이 비었을 때 보일 내용 */
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [changing, setChanging] = useState<AdminMember | null>(null);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  // 처음이거나, 고른 회원이 목록에서 빠지면(활성만 보다가 제한한 경우) 첫 번째 회원을 보인다
  const selected = members.content.find((member) => member.id === selectedId) ?? members.content.at(0);

  // "보기"를 눌렀는데 선택한 회원이 화면 밖이면 보이게 옮긴다
  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  function afterChange(member: AdminMember) {
    setNotice(`‘${member.nickname}’ 회원의 이용${member.suspended ? " 제한을 해제했어요" : "을 제한했어요"}`);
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
          { label: "닉네임", width: 17 },
          { label: "이메일", width: 29 },
          { label: "가입일", width: 16 },
          { label: "활동", width: 9 },
          { label: "상태", width: 15 },
        ]}
        rows={members.content.map((member) => ({
          id: member.id,
          cells: [
            member.nickname,
            member.email,
            formatDate(member.createdAt),
            formatCount(member.postCount + member.commentCount + member.reviewCount),
            <AdminStatus key="status" status={member.suspended ? "이용 제한" : "활성"} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(members.page)} totalPages={members.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        <MemberDetail
          // 다른 회원을 고르거나 상태가 바뀌면 계정 상태 선택을 지금 상태로 되돌린다
          key={`${selected.id}|${selected.sanctionId}`}
          member={selected}
          busy={refreshing}
          onSave={() => setChanging(selected)}
        />
      </div>
      <SanctionModal
        // 회원마다 입력과 오류를 처음 상태로 되돌린다
        key={changing?.id ?? "closed"}
        member={changing}
        onClose={() => setChanging(null)}
        onDone={afterChange}
        onStale={() => startRefresh(() => router.refresh())}
      />
    </>
  );
}
