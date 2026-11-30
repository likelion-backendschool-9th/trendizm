import styles from "@/app/mypage/points/page.module.css";
import Pagination from "@/components/Pagination";

// 와이어프레임: 포인트 내역 (mypage/points)
// 마이페이지에서 이 화면만 모양이 다르다: 보라색 잔액 카드 + 충전 카드를 나란히 두고, 그 아래에 거래 내역 목록.
// 색·모서리는 styles/tokens.css의 --c-* 토큰, 배치는 page.module.css에 있다. 경로와 왼쪽 메뉴는 마이페이지 공통 틀(MypageShell)이 그린다.

const BALANCE = 1200;

const CHARGE_AMOUNTS = [1000, 5000, 10000];

const PAYMENT_METHODS = [{ value: "card", label: "신용·체크카드" }];

/** 거래 종류. 거래 내역의 걸러 보기(적립·사용·충전)와 같은 갈래다 */
type TransactionKind = "적립" | "사용" | "충전";

const TRANSACTIONS: {
  id: number;
  kind: TransactionKind;
  date: string;
  description: string;
  change: string;
  balance: string;
}[] = [
  { id: 1, kind: "사용", date: "2026.11.14", description: "트렌드 정보 해금", change: "−100 P", balance: "1,200 P" },
  { id: 2, kind: "적립", date: "2026.11.12", description: "댓글 작성 보상", change: "+50 P", balance: "1,300 P" },
  { id: 3, kind: "적립", date: "2026.11.10", description: "콘텐츠 평가 참여", change: "+50 P", balance: "1,250 P" },
  { id: 4, kind: "충전", date: "2026.11.05", description: "포인트 충전", change: "+1,000 P", balance: "1,200 P" },
];

// 거래 내역 전체 페이지 수 (목업)
const TOTAL_PAGES = 5;

const TRANSACTION_FILTERS = ["전체", "적립", "사용", "충전"];

// 와이어프레임에서 처음 선택된 충전 금액
const DEFAULT_AMOUNT = 5000;

export default function PointsPage() {
  return (
    <main className={styles.page}>
      <h1 className="sr-only">포인트 내역</h1>

      <div className={styles.top}>
        <section aria-labelledby="points-balance" className={styles.balance}>
          <h2 id="points-balance" className={styles.balanceTitle}>
            보유 포인트
          </h2>
          <p className={`num ${styles.balanceValue}`}>
            {BALANCE.toLocaleString()}
            <span className={styles.balanceUnit}>P</span>
          </p>
          <p className={styles.balanceNote}>포인트를 충전하고 적립·사용 내역을 확인하세요.</p>
        </section>

        <section aria-labelledby="points-charge" className={styles.charge}>
          <h2 id="points-charge" className={styles.chargeTitle}>
            포인트 충전
          </h2>
          {/* TODO: 충전(결제) 요청 연결 */}
          <form className={styles.chargeForm}>
            <fieldset className={styles.amounts}>
              <legend className={styles.legend}>충전할 금액을 선택하세요.</legend>
              {[
                ...CHARGE_AMOUNTS.map((amount) => ({
                  value: String(amount),
                  label: `${amount.toLocaleString()} P`,
                })),
                { value: "custom", label: "직접 입력" },
              ].map((option) => (
                // 고른 금액의 모양은 CSS가 input:checked를 보고 바꾼다
                <label key={option.value} className={`num ${styles.amount}`}>
                  <input
                    type="radio"
                    name="amount"
                    value={option.value}
                    defaultChecked={option.value === String(DEFAULT_AMOUNT)}
                    className="sr-only"
                  />
                  {option.label}
                </label>
              ))}
            </fieldset>

            {/* '직접 입력'을 골랐을 때만 보인다(.amounts:has(...)) */}
            <label className={styles.custom}>
              <span className="sr-only">충전할 포인트</span>
              <input
                type="number"
                name="customAmount"
                step={1000}
                min={1000}
                placeholder="1,000 P 단위로 입력"
                className={`num ${styles.customInput}`}
              />
              <span aria-hidden className={styles.customUnit}>
                P
              </span>
            </label>

            <label className={styles.method}>
              <span className={styles.methodLabel}>결제 수단</span>
              <select name="paymentMethod" defaultValue={PAYMENT_METHODS[0].value} className={styles.methodSelect}>
                {PAYMENT_METHODS.map((method) => (
                  <option key={method.value} value={method.value}>
                    {method.label}
                  </option>
                ))}
              </select>
            </label>

            {/* TODO: 선택한 금액에 맞춰 갱신 */}
            <p className={styles.picked}>
              <span>선택한 포인트</span>
              <b className="num">5,000 P / 5,000원</b>
            </p>

            <button type="submit" className={styles.submit}>
              포인트 충전하기
            </button>
            <p className={styles.chargeNote}>결제 완료 후 포인트가 잔액에 반영됩니다.</p>
          </form>
        </section>
      </div>

      <section aria-labelledby="points-history" className={styles.history}>
        <div className={styles.historyHead}>
          <h2 id="points-history" className={styles.historyTitle}>
            거래 내역
          </h2>
          {/* TODO: 필터 연결 */}
          <div role="group" aria-label="내역 종류" className={styles.filters}>
            {TRANSACTION_FILTERS.map((filter, index) => (
              <button key={filter} type="button" aria-pressed={index === 0} className={styles.filter}>
                {filter}
              </button>
            ))}
          </div>
        </div>

        <ul className={styles.list}>
          {TRANSACTIONS.map((transaction) => (
            <li key={transaction.id} className={styles.row}>
              <span className={styles.kind} data-kind={transaction.kind}>
                {transaction.kind}
              </span>
              <span className={styles.what}>
                <span className={styles.description}>{transaction.description}</span>
                <time className={`num ${styles.date}`}>{transaction.date}</time>
              </span>
              <span className={styles.amounts2}>
                <span className={`num ${styles.change}`} data-kind={transaction.kind}>
                  {transaction.change}
                </span>
                <span className={`num ${styles.rest}`}>잔액 {transaction.balance}</span>
              </span>
            </li>
          ))}
        </ul>

        {/* TODO: 실제 현재 페이지와 전체 페이지 수 연결 */}
        <Pagination currentPage={1} totalPages={TOTAL_PAGES} classNames={{ nav: styles.pager, item: styles.pagerItem }} />
      </section>
    </main>
  );
}
