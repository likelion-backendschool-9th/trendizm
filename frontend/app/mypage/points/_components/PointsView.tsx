"use client";

import * as PortOne from "@portone/browser-sdk/v2";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import styles from "@/app/mypage/points/page.module.css";
import {
  CHARGE_RULE,
  HISTORY_FILTERS,
  HISTORY_LABELS,
  type PaymentConfig,
  type PointBalance,
  type PointCharge,
  type PointHistory,
  type RefundableCharge,
} from "@/app/mypage/points/_lib/types";
import ConfirmDialog from "@/app/mypage/points/_components/ConfirmDialog";
import NoticeDialog, { type Notice } from "@/app/mypage/points/_components/NoticeDialog";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toApiPage, type PageResponse } from "@/lib/api/types";

// 포인트 내역: 보유 포인트, 충전(포트원 결제창), 거래 내역.
// 충전 흐름: 주문 만들기(POST /api/points/charges) → 포트원 결제창 → 결제 확인(POST /api/points/charges/confirm).
// 포인트는 서버가 포트원에 조회해 확인한 뒤에만 지급한다. 결제창 결과만 보고 화면에서 성공으로 치지 않는다.
// 모바일 결제창은 다른 주소로 넘어갔다가 redirectUrl(이 화면)로 돌아오므로, 주소의 ?paymentId=를 보고 결제 확인을 이어서 한다.

const QUICK_AMOUNTS = [1_000, 5_000, 10_000];
const DEFAULT_AMOUNT = 5_000;
const HISTORY_PAGE_SIZE = 10;
/** 결제창이 돌려준 값. 모바일은 이 화면으로 돌아오며 주소에 붙는다 */
const RETURN_PARAMS = ["paymentId", "code", "message", "pgCode", "pgMessage", "transactionType", "txId"];

export default function PointsView({ payment }: { payment: PaymentConfig }) {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const filter = HISTORY_FILTERS.find((item) => item.slug === searchParams.get("type")) ?? HISTORY_FILTERS[0];
  const page = toApiPage(searchParams.get("page"));

  const [balance, setBalance] = useState<number | null>(null);
  const [histories, setHistories] = useState<PageResponse<PointHistory> | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  /** 충전하면 올려서 잔액·내역을 다시 받는다 */
  const [reloadKey, setReloadKey] = useState(0);
  /** 지금 직접 환불할 수 있는 충전(결제 후 7일 안, 남은 포인트가 있음) */
  const [refundables, setRefundables] = useState<RefundableCharge[]>([]);
  /** 환불할지 묻는 중인 충전 */
  const [refundTarget, setRefundTarget] = useState<RefundableCharge | null>(null);
  const [refunding, setRefunding] = useState(false);

  const [choice, setChoice] = useState<string>(String(DEFAULT_AMOUNT));
  const [customAmount, setCustomAmount] = useState("");
  const customInputRef = useRef<HTMLInputElement>(null);
  const [method, setMethod] = useState(payment.methods[0]?.value ?? "");
  /** 모바일 결제창에서 돌아왔을 때 주소에 붙은 결과. 처음 그릴 때 한 번만 읽는다 */
  const [returned] = useState(() => readReturn(searchParams));
  const [charging, setCharging] = useState(() => returned !== null && returned.code === null);
  // 주소의 message는 누구나 넣을 수 있어서(피싱 문구 등) 보여 주지 않고, pgCode로 취소인지만 보고 고정 문구를 쓴다
  const [notice, setNotice] = useState<Notice | null>(() =>
    returned?.code ? { tone: "danger", text: failText(returned.pgCode, null) } : null,
  );
  /** 포트원 SDK를 받지 못함. SDK가 실패를 기억해서 새로고침 전에는 다시 눌러도 실패하고 주문만 쌓이므로 버튼을 끈다 */
  const [sdkFailed, setSdkFailed] = useState(false);

  const amount = choice === "custom" ? Number(customAmount) : Number(choice);
  const amountValid =
    Number.isInteger(amount) && amount >= CHARGE_RULE.min && amount <= CHARGE_RULE.max && amount % CHARGE_RULE.unit === 0;
  const paymentReady = payment.storeId !== "" && payment.methods.length > 0;
  // 직접 입력에 값을 넣었는데 규칙에 맞지 않을 때만 안내한다
  const amountError =
    choice !== "custom" || customAmount === "" || amountValid
      ? null
      : amount % CHARGE_RULE.unit !== 0
        ? "1,000 P 단위로 입력해 주세요."
        : "1,000 P부터 100,000 P까지 충전할 수 있어요.";

  // 잔액은 충전 뒤에만 다시 받는다(탭·페이지를 바꿀 때는 받지 않는다). 받지 못하면 "-"로 둔다
  useEffect(() => {
    let cancelled = false;
    apiFetch<PointBalance>("/api/points/me")
      .then((response) => {
        if (!cancelled) setBalance(response.balance);
      })
      .catch(() => {
        // 401이면 apiFetch가 로그인 화면으로 보낸다. 다른 실패는 내역 쪽 안내로 충분하다
      });
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  // 환불할 수 있는 충전도 충전·환불 뒤에만 다시 받는다. 받지 못하면 목록을 숨긴다
  useEffect(() => {
    let cancelled = false;
    apiFetch<RefundableCharge[]>("/api/points/charges/refundable")
      .then((response) => {
        if (!cancelled) setRefundables(response);
      })
      .catch(() => {
        if (!cancelled) setRefundables([]);
      });
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  /** 남은 포인트만큼 결제를 일부 취소한다. 결과는 팝업으로 알리고 잔액·내역·환불 목록을 다시 받는다 */
  async function refund(target: RefundableCharge) {
    setRefunding(true);
    try {
      const charge = await apiFetch<PointCharge>(`/api/points/charges/${target.id}/refund`, { method: "POST" });
      // 결제사가 접수만 했으면 PAID인 채로 온다. 서버가 잠시 뒤 결제사에 다시 확인해 마무리한다
      setNotice(
        charge.status === "REFUNDED"
          ? {
              tone: "success",
              title: "환불 완료",
              text: `${charge.refundedAmount.toLocaleString()}원을 환불했어요. 카드사에 따라 취소가 반영되기까지 며칠 걸릴 수 있어요.`,
            }
          : {
              tone: "info",
              title: "환불 접수",
              text: `${charge.refundedAmount.toLocaleString()}원 환불을 접수했어요. 결제사에서 처리되면 완료돼요.`,
            },
      );
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) {
        setNotice({ tone: "danger", title: "환불 실패", text: refundFailText(error) });
      }
    } finally {
      setRefunding(false);
      setRefundTarget(null);
      setReloadKey((key) => key + 1);
    }
  }

  useEffect(() => {
    let cancelled = false;
    const query = new URLSearchParams({ type: filter.api, page: String(page), size: String(HISTORY_PAGE_SIZE) });
    apiFetch<PageResponse<PointHistory>>(`/api/points?${query}`)
      .then((response) => {
        if (!cancelled) {
          setHistories(response);
          setLoadError(null);
        }
      })
      .catch((error) => {
        // 401이면 apiFetch가 로그인 화면으로 보낸다
        if (!cancelled && error instanceof ApiError && error.status !== 401) {
          setLoadError(error.message);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [filter.api, page, reloadKey]);

  /** 결제 확인 결과를 알리고 잔액·내역을 다시 받는다 */
  const showConfirmed = useCallback((result: Notice | null) => {
    if (result) {
      setNotice(result);
    }
    setReloadKey((key) => key + 1);
  }, [setNotice]);

  // 모바일 결제창에서 돌아왔을 때: 주소에서 결제 결과를 지우고, 실패가 아니면 결제 확인을 이어서 한다(한 번만)
  const handledReturn = useRef(false);
  useEffect(() => {
    if (!returned || handledReturn.current) {
      return;
    }
    handledReturn.current = true;
    const rest = new URLSearchParams(window.location.search);
    RETURN_PARAMS.forEach((name) => rest.delete(name));
    router.replace(withQuery(pathname, rest), { scroll: false });
    if (returned.code === null) {
      confirmCharge(returned.orderId)
        .then(showConfirmed)
        .finally(() => setCharging(false));
    }
  }, [returned, pathname, router, showConfirmed]);

  function pickAmount(value: string) {
    setChoice(value);
    if (value === "custom") {
      // 입력칸은 '직접 입력'이 골라진 뒤 CSS로 보이므로, 다시 그린 다음 초점을 옮긴다
      requestAnimationFrame(() => customInputRef.current?.focus());
    }
  }

  async function charge(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const selected = payment.methods.find((item) => item.value === method);
    if (!amountValid || !selected || charging || sdkFailed) {
      return;
    }
    setCharging(true);
    setNotice(null);
    try {
      const order = await apiFetch<PointCharge>("/api/points/charges", { method: "POST", body: { amount } });
      const response = await PortOne.requestPayment({
        storeId: payment.storeId,
        channelKey: selected.channelKey,
        paymentId: order.orderId,
        orderName: order.orderName,
        totalAmount: order.amount,
        currency: "KRW",
        payMethod: selected.payMethod,
        ...(selected.easyPayProvider ? { easyPay: { easyPayProvider: selected.easyPayProvider } } : {}),
        // 모바일은 결제창이 다른 주소로 넘어갔다가 여기로 돌아온다(위 effect가 이어서 확인한다)
        redirectUrl: `${window.location.origin}${pathname}`,
      });
      if (!response) {
        return;
      }
      if (response.code !== undefined) {
        // 사용자가 결제창을 닫았거나 결제가 실패한 경우. 이 주문은 READY로 남고(포인트 없음), 다시 누르면 새 주문을 만든다
        setNotice({ tone: "danger", text: failText(response.pgCode, response.message) });
        return;
      }
      showConfirmed(await confirmCharge(order.orderId));
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status !== 401) {
          setNotice({ tone: "danger", text: error.message });
        }
      } else {
        // 포트원 SDK를 받지 못했거나 결제창을 열기 전에 던진 오류(잘못된 채널·값 등). 원인은 콘솔에서 확인한다.
        // SDK는 한 번 실패하면 새로고침 전까지 같은 실패를 돌려주므로, 버튼을 끄고 새로고침을 안내한다
        console.error("포트원 결제창 오류", error);
        setSdkFailed(true);
        setNotice({ tone: "danger", text: "결제창을 열지 못했어요. 페이지를 새로고침한 뒤 다시 시도해 주세요." });
      }
    } finally {
      setCharging(false);
    }
  }

  function changeFilter(slug: string) {
    const query = new URLSearchParams(searchParams.toString());
    query.delete("page");
    if (slug === HISTORY_FILTERS[0].slug) {
      query.delete("type");
    } else {
      query.set("type", slug);
    }
    router.replace(withQuery(pathname, query), { scroll: false });
  }

  return (
    <main className={styles.page}>
      <h1 className="sr-only">포인트 내역</h1>

      <div className={styles.top}>
        <section aria-labelledby="points-balance" className={styles.balance}>
          <h2 id="points-balance" className={styles.balanceTitle}>
            보유 포인트
          </h2>
          <p className={`num ${styles.balanceValue}`}>
            {balance === null ? "-" : balance.toLocaleString()}
            <span className={styles.balanceUnit}>P</span>
          </p>
          <p className={styles.balanceNote}>포인트를 충전하고 적립·사용 내역을 확인하세요.</p>
        </section>

        <section aria-labelledby="points-charge" className={styles.charge}>
          <h2 id="points-charge" className={styles.chargeTitle}>
            포인트 충전
          </h2>
          {/* 금액 검사는 amountValid·amountError가 한다. 브라우저 기본 검사를 켜 두면 숨은 '직접 입력' 칸에 남은
              값(예: 200000)이 max를 넘을 때 제출이 조용히 막힌다("invalid form control ... is not focusable") */}
          <form className={styles.chargeForm} onSubmit={charge} noValidate>
            <fieldset className={styles.amounts} disabled={charging}>
              <legend className={styles.legend}>충전할 금액을 선택하세요.</legend>
              {[
                ...QUICK_AMOUNTS.map((value) => ({ value: String(value), label: `${value.toLocaleString()} P` })),
                { value: "custom", label: "직접 입력" },
              ].map((option) => (
                // 고른 금액의 모양은 CSS가 input:checked를 보고 바꾼다
                <label key={option.value} className={`num ${styles.amount}`}>
                  <input
                    type="radio"
                    name="amount"
                    value={option.value}
                    checked={choice === option.value}
                    onChange={() => pickAmount(option.value)}
                    className="sr-only"
                  />
                  {option.label}
                </label>
              ))}
            </fieldset>

            {/* '직접 입력'을 골랐을 때만 보인다(.amounts:has(...)) */}
            <label className={`${styles.custom} ${amountError ? styles.customInvalid : ""}`}>
              <span className="sr-only">충전할 포인트</span>
              <input
                ref={customInputRef}
                type="number"
                name="customAmount"
                step={CHARGE_RULE.unit}
                min={CHARGE_RULE.min}
                max={CHARGE_RULE.max}
                value={customAmount}
                onChange={(event) => setCustomAmount(event.target.value)}
                placeholder="1,000 P 단위로 입력"
                className={`num ${styles.customInput}`}
                disabled={charging}
                aria-invalid={amountError !== null}
                aria-describedby={amountError ? "points-amount-error" : undefined}
              />
              <span aria-hidden className={styles.customUnit}>
                P
              </span>
            </label>
            {amountError && (
              <p id="points-amount-error" role="alert" className={styles.amountError}>
                {amountError}
              </p>
            )}

            <label className={styles.method}>
              <span className={styles.methodLabel}>결제 수단</span>
              <select
                name="paymentMethod"
                value={method}
                onChange={(event) => setMethod(event.target.value)}
                className={styles.methodSelect}
                disabled={charging || !paymentReady}
              >
                {payment.methods.map((item) => (
                  <option key={item.value} value={item.value}>
                    {item.label}
                  </option>
                ))}
              </select>
            </label>

            <p className={styles.picked}>
              <span>선택한 포인트</span>
              <b className="num">
                {amountValid ? `${amount.toLocaleString()} P / ${amount.toLocaleString()}원` : "1,000 ~ 100,000 P"}
              </b>
            </p>

            <button type="submit" className={styles.submit} disabled={!amountValid || charging || !paymentReady || sdkFailed}>
              {charging ? "결제 진행 중..." : "포인트 충전하기"}
            </button>
            <p className={styles.chargeNote}>
              {paymentReady
                ? "1,000원 = 1,000 P · 1,000원부터 100,000원까지 1,000원 단위로 충전할 수 있어요. 결제가 확인되면 잔액에 반영됩니다."
                : "지금은 결제를 준비 중이라 충전할 수 없어요."}
            </p>
          </form>

        </section>
      </div>

      {/* 보유 포인트·충전 카드 아래에 따로 둔다(충전 카드에 넣으면 왼쪽 보유 포인트 카드가 같이 길어진다) */}
      {refundables.length > 0 && (
        <section aria-labelledby="points-refund" className={styles.refund}>
          <h2 id="points-refund" className={styles.refundTitle}>
            환불할 수 있는 충전
          </h2>
          <ul className={styles.refundList}>
            {refundables.map((item) => (
              <li key={item.id} className={styles.refundRow}>
                <span className={styles.refundWhat}>
                  <span className={styles.refundHead}>
                    <span className={`num ${styles.refundName}`}>{item.amount.toLocaleString()} P 충전</span>
                    <span className={`num ${styles.refundDate}`}>{formatDate(item.approvedAt)} 결제</span>
                  </span>
                  <span className={`num ${styles.refundMeta}`}>
                    환불 가능 최대 {item.refundableAmount.toLocaleString()}원 · {formatDate(item.refundableUntil)}까지
                  </span>
                </span>
                <button
                  type="button"
                  className={styles.refundButton}
                  onClick={() => setRefundTarget(item)}
                  disabled={refunding || charging}
                >
                  환불
                </button>
              </li>
            ))}
          </ul>
          <p className={styles.chargeNote}>
            결제 후 7일 안에 쓰고 남은 충전 포인트만 환불할 수 있어요. 적립 포인트를 먼저 쓴 것으로 계산하고, 적립 포인트는 환불되지 않아요.
          </p>
        </section>
      )}

      {/* 충전 결과(완료·확인 중·실패)는 팝업으로 띄우고 확인을 누르면 지운다 */}
      <NoticeDialog notice={notice} onClose={() => setNotice(null)} />
      <ConfirmDialog
        open={refundTarget !== null}
        title="환불할까요?"
        confirmLabel="환불하기"
        busy={refunding}
        onConfirm={() => refundTarget && refund(refundTarget)}
        onCancel={() => setRefundTarget(null)}
      >
        {refundTarget && (
          <>
            <dl className={styles.dialogSummary}>
              <div>
                <dt>충전</dt>
                <dd className="num">{refundTarget.amount.toLocaleString()} P</dd>
              </div>
              <div>
                <dt>결제일</dt>
                <dd className="num">{formatDate(refundTarget.approvedAt)}</dd>
              </div>
              <div>
                <dt>환불 금액</dt>
                <dd className={`num ${styles.dialogStrong}`}>최대 {refundTarget.refundableAmount.toLocaleString()}원</dd>
              </div>
            </dl>
            <p className={styles.dialogNote}>그사이 쓴 포인트를 빼고 남은 만큼 결제한 수단으로 취소돼요. 되돌릴 수 없어요.</p>
          </>
        )}
      </ConfirmDialog>

      <section aria-labelledby="points-history" className={styles.history}>
        <div className={styles.historyHead}>
          <h2 id="points-history" className={styles.historyTitle}>
            거래 내역
          </h2>
          <div role="group" aria-label="내역 종류" className={styles.filters}>
            {HISTORY_FILTERS.map((item) => (
              <button
                key={item.slug}
                type="button"
                aria-pressed={item.slug === filter.slug}
                className={styles.filter}
                onClick={() => changeFilter(item.slug)}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>

        {loadError ? (
          <p role="alert" className="notice notice-danger">
            {loadError}
          </p>
        ) : histories === null ? (
          <p className="empty">불러오는 중...</p>
        ) : histories.content.length === 0 ? (
          <p className="empty">아직 {filter.slug === "all" ? "" : `${filter.label} `}내역이 없어요.</p>
        ) : (
          <ul className={styles.list}>
            {histories.content.map((history) => {
              const label = historyLabel(history);
              return (
                <li key={history.id} className={styles.row}>
                  <span className={styles.kind} data-kind={label.kind}>
                    {label.tag}
                  </span>
                  <span className={styles.what}>
                    <span className={styles.description}>{label.description}</span>
                    <time dateTime={history.createdAt} className={`num ${styles.date}`}>
                      {formatDate(history.createdAt)}
                    </time>
                  </span>
                  <span className={styles.amounts2}>
                    <span className={`num ${styles.change}`} data-kind={label.kind}>
                      {formatChange(history.amount)}
                    </span>
                    <span className={`num ${styles.rest}`}>잔액 {history.balanceAfter.toLocaleString()} P</span>
                  </span>
                </li>
              );
            })}
          </ul>
        )}

        {histories !== null && histories.totalPages > 1 && (
          <Pagination
            currentPage={histories.page + 1}
            totalPages={histories.totalPages}
            classNames={{ nav: styles.pager, item: styles.pagerItem }}
          />
        )}
      </section>
    </main>
  );
}

/**
 * 서버가 포트원에 결제를 조회해 확인하고 포인트를 지급한다. 화면에 띄울 결과를 돌려준다.
 * 로그인이 풀려 로그인 화면으로 가는 중(401)이면 null이다
 */
async function confirmCharge(orderId: string): Promise<Notice | null> {
  try {
    const charge = await apiFetch<PointCharge>("/api/points/charges/confirm", { method: "POST", body: { orderId } });
    return { tone: "success", text: `${charge.amount.toLocaleString()} P를 충전했어요.` };
  } catch (error) {
    if (!(error instanceof ApiError)) {
      return { tone: "danger", text: "결제 확인 중 문제가 생겼어요. 잠시 뒤 새로고침해 주세요." };
    }
    if (error.status === 401) {
      return null;
    }
    if (error.code === "POINT_CHARGE_NOT_PAID") {
      // 결제는 끝났지만 아직 포트원에 반영되지 않은 경우. 웹훅이 오면 지급된다
      return { tone: "info", text: "결제를 확인하고 있어요. 잠시 뒤 새로고침하면 잔액에 반영돼요." };
    }
    return { tone: "danger", text: error.message };
  }
}

/** 모바일 결제창이 돌아오며 붙인 결과. 결제창을 거치지 않았으면 null. code가 있으면 실패다 */
function readReturn(
  params: URLSearchParams,
): { orderId: string; code: string | null; pgCode: string | null; message: string | null } | null {
  const orderId = params.get("paymentId");
  return orderId
    ? { orderId, code: params.get("code"), pgCode: params.get("pgCode"), message: params.get("message") }
    : null;
}

/** 환불 실패 문구. 서버가 알려 준 이유(기간 지남, 남은 포인트 없음 등)를 그대로 보여 준다 */
function refundFailText(error: unknown): string {
  if (error instanceof ApiError && error.code === "POINT_PG_UNAVAILABLE") {
    return "결제사 응답을 확인하지 못했어요. 환불이 처리 중일 수 있으니 잠시 뒤 다시 확인하고, 반영되지 않으면 문의해 주세요.";
  }
  return error instanceof ApiError ? error.message : "환불하지 못했어요. 잠시 뒤 다시 시도해 주세요.";
}

/** 쿼리가 비었으면 경로만. URLSearchParams.size는 Safari 17부터라(Next 16은 Safari 16.4부터 지원) toString()으로 본다 */
function withQuery(pathname: string, query: URLSearchParams): string {
  const qs = query.toString();
  return qs ? `${pathname}?${qs}` : pathname;
}

/** 내역 종류의 화면 이름. 백엔드에 종류가 늘었는데 표에 없으면 금액 부호로 적립·사용 기본값을 쓴다(화면이 깨지지 않게) */
function historyLabel(history: PointHistory) {
  return (
    HISTORY_LABELS[history.type] ??
    (history.amount > 0
      ? { kind: "적립", tag: "적립", description: "포인트 적립" }
      : { kind: "사용", tag: "사용", description: "포인트 사용" })
  );
}

/** 결제창 실패 문구. 사용자가 결제창을 닫은 경우는 우리 문구로, 그 밖에는 포트원 메시지를 그대로 보여 준다 */
function failText(pgCode: string | null | undefined, message: string | null | undefined): string {
  // 포트원은 취소를 pgCode나 "[PAY_PROCESS_CANCELED] 사용자가 결제를 취소하였습니다" 같은 메시지로 알려 준다
  if (pgCode === "PAY_PROCESS_CANCELED" || message?.includes("PAY_PROCESS_CANCELED")) {
    return "결제를 취소했어요.";
  }
  return message || "결제를 완료하지 못했어요.";
}

/** 2026-12-04T11:13:36 → 2026.12.04 */
function formatDate(value: string): string {
  return value.slice(0, 10).replaceAll("-", ".");
}

/** +1,000 P / −100 P */
function formatChange(amount: number): string {
  return `${amount > 0 ? "+" : "−"}${Math.abs(amount).toLocaleString()} P`;
}
