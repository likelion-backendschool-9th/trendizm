"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import { formatCount, formatDateTime } from "@/app/admin/_lib/format";
import ReasonModal from "@/app/admin/points/_components/ReasonModal";
import {
  chargeAction,
  chargeStatusLabel,
  paymentStatusLabel,
  type AdminPointCharge,
  type AdminPointChargeDetail,
} from "@/app/admin/points/_lib/types";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";

const WON = (amount: number) => `${formatCount(amount)}원`;

// 충전 목록과 아래 "선택한 충전". "보기"로 고르고, 환불·취소·다시 확인이 끝나면 목록과 현황을 다시 받는다.
export default function ChargeTable({
  charges,
  empty,
}: {
  charges: PageResponse<AdminPointCharge>;
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  // 환불·취소 뒤 상세를 다시 받을 때까지 버튼을 확정할 수 없다. 그 전에는 초점을 옮기지 않는다
  const [detailSettling, setDetailSettling] = useState(false);
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  // 목록이 비면 상세 요청이 없어 기다림이 안 끝난다. 그때는 안내로 바로 옮긴다
  const armFocus = useRefreshFocus(
    refreshing || (detailSettling && charges.content.length > 0),
    charges.content,
    actionRef,
    titleRef,
    emptyRef,
  );
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [detail, setDetail] = useState<AdminPointChargeDetail | null>(null);
  const [detailError, setDetailError] = useState("");
  const [notice, setNotice] = useState("");
  // 사유 팝업의 대상. 열 때 충전 id·주문번호를 고정한다. 실패 뒤 목록을 다시 받아 선택이 다른 충전으로 넘어가도
  // 팝업은 처음 고른 충전만 처리한다(다시 눌러 다른 충전이 환불되지 않게)
  const [target, setTarget] = useState<{ id: number; orderId: string; mode: "refund" | "void" } | null>(null);
  const [opened, setOpened] = useState(0);
  const [version, setVersion] = useState(0);
  const resolving = useRef(false);
  const [resolvingUi, setResolvingUi] = useState(false);
  const detailRef = useRef<HTMLDivElement>(null);
  const selected = charges.content.find((charge) => charge.id === selectedId) ?? charges.content.at(0);

  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

  // 고른 충전 id나 처리 횟수(version)가 바뀔 때만 상세를 받는다. 목록을 다시 받으면 selected가 새 객체가 되지만
  // 같은 충전이면 다시 받지 않는다(처리 뒤 상세 요청이 두 번 나가지 않게, 금액 불일치면 포트원 조회도 한 번)
  const selectedChargeId = selected?.id;
  useEffect(() => {
    if (selectedChargeId === undefined) {
      return;
    }
    let ignore = false;
    apiFetch<AdminPointChargeDetail>(`/api/admin/points/charges/${selectedChargeId}`).then(
      (loaded) => {
        if (!ignore) {
          setDetail(loaded);
          setDetailError("");
        }
      },
      (error: unknown) => {
        if (!ignore) {
          setDetail(null);
          setDetailError(error instanceof ApiError ? error.message : "충전 정보를 불러오지 못했습니다.");
        }
      },
    ).finally(() => {
      if (!ignore) setDetailSettling(false);
    });
    return () => {
      ignore = true;
    };
  }, [selectedChargeId, version]);

  function afterChange(message: string, chargeId: number) {
    setNotice(message);
    setDetailSettling(true);
    setVersion((current) => current + 1);
    armFocus(chargeId);
    startRefresh(() => router.refresh());
  }

  async function resolve(charge: AdminPointChargeDetail) {
    if (resolving.current) {
      return;
    }
    resolving.current = true;
    setResolvingUi(true);
    setDetailError("");
    try {
      await apiFetch(`/api/admin/points/charges/${charge.id}/resolve`, { method: "POST" });
      afterChange(`‘${charge.orderId}’ 주문을 포트원에서 다시 확인했습니다.`, charge.id);
    } catch (error) {
      setDetailError(error instanceof ApiError ? error.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    } finally {
      resolving.current = false;
      setResolvingUi(false);
    }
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

  const current = detail?.id === selected.id ? detail : null;
  const action = current ? chargeAction(current) : chargeAction(selected);
  const busy = refreshing || resolvingUi || (detail !== null && detail.id !== selected.id);

  return (
    <>
      <AdminTable
        columns={[
          { label: "주문번호", width: 24 },
          { label: "회원", width: 16 },
          { label: "금액", width: 14 },
          { label: "결제일", width: 18 },
          { label: "상태", width: 14 },
        ]}
        rows={charges.content.map((charge) => ({
          id: charge.id,
          cells: [
            charge.orderId,
            charge.nickname,
            WON(charge.amount),
            charge.approvedAt ? formatDateTime(charge.approvedAt) : "-",
            <AdminStatus key="status" status={chargeStatusLabel(charge)} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(charges.page)} totalPages={charges.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        {detailError && (
          <p role="alert" className="field-error">
            {detailError}
          </p>
        )}
        {current || detailError ? (
          <AdminDetail
            title="선택한 충전"
            titleRef={titleRef}
            rows={
              current
                ? [
                    { label: "주문번호", value: current.orderId },
                    { label: "회원", value: `${current.nickname} (${current.email || "이메일 없음"})` },
                    { label: "금액", value: WON(current.amount) },
                    { label: "결제 상태", value: paymentStatusLabel(current.paymentStatus) },
                    { label: "지급 상태", value: <AdminStatus status={chargeStatusLabel(current)} /> },
                    { label: "결제일", value: current.approvedAt ? formatDateTime(current.approvedAt) : "-" },
                    { label: "환불 금액", value: WON(current.refundedAmount) },
                    { label: "환불일", value: current.refundedAt ? formatDateTime(current.refundedAt) : "-" },
                    { label: "환불 사유", value: current.refundReason || "-" },
                    { label: "처리한 관리자", value: current.refundedByNickname || "-" },
                    {
                      label: "환불할 수 있는 금액",
                      // 포트원에 연결하지 못하면 모른다. 결제 취소는 처리할 때 포트원에 다시 확인한다
                      value:
                        current.refundableAmount === null
                          ? "포트원에 확인하지 못했어요. 잠시 후 다시 열어 주세요."
                          : WON(current.refundableAmount),
                    },
                    // 금액 불일치 결제가 0원이면 포트원에서 이미 취소된 것이다. 전액 취소면 "결제 취소"로 기록을 닫을 수 있고,
                    // 일부 취소면 거절된다. 화면에서는 둘 다 0원이라 콘솔에서 확인하도록 알린다
                    ...(current.paymentStatus === "PAID" &&
                    current.grantStatus === "NOT_GRANTED" &&
                    !current.refunding &&
                    current.refundableAmount === 0
                      ? [
                          {
                            label: "안내",
                            value:
                              "포트원에서 이미 취소된 결제예요. 콘솔에서 취소 상태를 확인해 주세요. 전액 취소면 '결제 취소'로 기록을 닫을 수 있고, 일부만 취소됐으면 닫을 수 없어요.",
                          },
                        ]
                      : []),
                  ]
                : [
                    { label: "주문번호", value: selected.orderId },
                    { label: "회원", value: selected.nickname },
                    { label: "금액", value: WON(selected.amount) },
                    { label: "결제 상태", value: paymentStatusLabel(selected.paymentStatus) },
                    { label: "지급 상태", value: <AdminStatus status={chargeStatusLabel(selected)} /> },
                    { label: "결제일", value: selected.approvedAt ? formatDateTime(selected.approvedAt) : "-" },
                    { label: "환불할 수 있는 금액", value: detailError },
                  ]
            }
            actions={[
              {
                label: action.label,
                variant: "primary",
                buttonRef: actionRef,
                // 지급한 충전에서 돌려줄 포인트가 없으면(0) 보내도 거절되므로 끈다. 결제 취소는 포트원에서 이미 취소된
                // 결제를 닫는 데도 쓰여서 0이어도 켠다
                disabled:
                  action.kind === "none" ||
                  busy ||
                  (action.kind === "resolve" && !current) ||
                  (action.kind === "refund" && current?.refundableAmount === 0),
                onClick: () => {
                  if (action.kind === "resolve" && current) {
                    resolve(current);
                    return;
                  }
                  if (action.kind === "refund" || action.kind === "void") {
                    const charge = current ?? selected;
                    setTarget({ id: charge.id, orderId: charge.orderId, mode: action.kind });
                    setOpened((count) => count + 1);
                  }
                },
              },
            ]}
          />
        ) : (
          <p className="empty">불러오는 중...</p>
        )}
      </div>
      <ReasonModal
        key={opened}
        mode={target?.mode ?? null}
        chargeId={target?.id ?? null}
        onClose={() => setTarget(null)}
        onDone={() =>
          target &&
          afterChange(
            `‘${target.orderId}’ 주문을 ${target.mode === "void" ? "결제 취소" : "환불"}했습니다.`,
            target.id,
          )
        }
        // 실패해도 상태가 바뀌었을 수 있다(포트원 연결 실패면 환불 중으로 남는다). 목록·상세·현황을 다시 받는다
        onFailed={() => {
          setVersion((current) => current + 1);
          startRefresh(() => router.refresh());
        }}
      />
    </>
  );
}
