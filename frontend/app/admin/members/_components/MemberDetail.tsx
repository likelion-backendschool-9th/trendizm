"use client";

import { useState, type Ref } from "react";
import { AdminDetail } from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import MemberActivities from "@/app/admin/members/_components/MemberActivities";
import ReceivedAccuses from "@/app/admin/members/_components/ReceivedAccuses";
import SanctionHistory from "@/app/admin/members/_components/SanctionHistory";
import type { AdminMember } from "@/app/admin/members/_lib/types";
import styles from "@/app/admin/members/page.module.css";

// 선택한 회원의 이메일·활동, 계정 상태 선택, 제재 이력, 받은 신고, 작성한 활동. 상태를 바꿨을 때만 저장할 수 있다.
// 고른 상태는 부르는 쪽(MemberTable)이 들고 있다. 팝업을 취소하면 지금 상태로 되돌려야 하기 때문이다.
export default function MemberDetail({
  member,
  suspended,
  onChangeSuspended,
  statusRef,
  titleRef,
  busy,
  onSave,
}: {
  member: AdminMember;
  /** 계정 상태 선택에서 고른 값. 저장하기 전에는 member.suspended와 다를 수 있다 */
  suspended: boolean;
  onChangeSuspended: (suspended: boolean) => void;
  /** 팝업을 취소로 닫은 뒤 초점을 돌려줄 계정 상태 선택 */
  statusRef: Ref<HTMLSelectElement>;
  /** 그 회원이 목록에서 빠졌을 때 초점을 받는 상세 제목 */
  titleRef: Ref<HTMLHeadingElement>;
  /** 저장한 뒤 목록을 다시 받는 중인지 */
  busy: boolean;
  /** 바꾼 상태(지금과 반대)로 저장하려고 할 때 */
  onSave: () => void;
}) {
  // 관리자는 제한할 수 없다. DB에서 직접 제한된 관리자라면 풀 수는 있다
  const locked = member.admin && !member.suspended;
  // 다른 회원을 고르면 이 컴포넌트가 새로 만들어져 닫힌 상태로 돌아간다
  const [activitiesOpen, setActivitiesOpen] = useState(false);

  return (
    <>
      <AdminDetail
      title={`선택한 회원 · ${member.nickname}`}
      titleRef={titleRef}
      rows={[
        { label: "이메일", value: member.email },
        {
          label: "활동",
          value: `작성 글 ${formatCount(member.postCount)}개 · 댓글 ${formatCount(member.commentCount)}개 · 평점 ${formatCount(member.reviewCount)}개`,
        },
      ]}
      actions={[
        {
          label: "활동 보기",
          pressed: activitiesOpen,
          onClick: () => setActivitiesOpen((open) => !open),
        },
        {
          label: "상태 저장",
          variant: "primary",
          disabled: busy || suspended === member.suspended,
          onClick: onSave,
        },
      ]}
    >
      <label className={`field ${styles.status}`}>
        <span className="field-label">계정 상태</span>
        <select
          ref={statusRef}
          name="status"
          value={suspended ? "suspended" : "active"}
          disabled={locked || busy}
          onChange={(event) => onChangeSuspended(event.target.value === "suspended")}
          className="select select-sm"
        >
          <option value="active">활성</option>
          <option value="suspended">이용 제한</option>
        </select>
        {locked && <span className="field-hint">관리자 계정은 이용을 제한할 수 없어요.</span>}
      </label>
      {/* 상태를 저장하면 sanctionId가 바뀌어 제재 이력만 새로 받는다 */}
      <SanctionHistory key={member.sanctionId ?? "none"} memberId={member.id} />
      <ReceivedAccuses memberId={member.id} />
      </AdminDetail>
      {activitiesOpen && <MemberActivities memberId={member.id} />}
    </>
  );
}
