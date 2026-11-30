import type { ReactNode } from "react";
import styles from "@/app/admin/_components/AdminParts.module.css";
import Icon from "@/components/Icon";

// 관리자 화면에서 반복되는 작은 부품들.
// 구역 제목, 세로 쌓기, 현황 숫자 상자, 필터 알약 줄, 검색창, 도구 줄, 목록 표, 상태 배지, 선택한 항목 카드.
// 모양은 공용 클래스(.stat, .chip, .input, .table, .badge, .card)가, 배치는 AdminParts.module.css가 정한다.

export function AdminHeading({
  children,
  description,
  action,
}: {
  children: ReactNode;
  // 제목 아래 한 줄 설명
  description?: ReactNode;
  // 제목 오른쪽 버튼 (예: 콘텐츠 등록)
  action?: ReactNode;
}) {
  return (
    <div className={styles.heading}>
      <div>
        <h2 className={styles.headingTitle}>{children}</h2>
        {description && <p className={styles.headingDesc}>{description}</p>}
      </div>
      {action}
    </div>
  );
}

// 구역 제목 아래의 부품들을 같은 간격으로 세로로 쌓는다.
export function AdminStack({ children }: { children: ReactNode }) {
  return <div className={styles.stack}>{children}</div>;
}

export function AdminStats({
  stats,
}: {
  stats: { label: string; value: string }[];
}) {
  return (
    <dl className={styles.stats}>
      {stats.map((stat) => (
        <div key={stat.label} className="stat">
          <dt className="stat-label">{stat.label}</dt>
          <dd className="stat-value">{stat.value}</dd>
        </div>
      ))}
    </dl>
  );
}

// 목록 위 도구 줄. 왼쪽에 필터 묶음, 오른쪽에 검색창을 한 줄로 놓고, 좁으면 줄을 바꾼다.
export function AdminToolbar({ children }: { children: ReactNode }) {
  return <div className={styles.toolbar}>{children}</div>;
}

export function AdminFilters({
  label,
  filters,
}: {
  label: string;
  filters: string[];
}) {
  return (
    // TODO: 필터 연결
    <div role="group" aria-label={label} className={`chip-group ${styles.filters}`}>
      {filters.map((filter, index) => (
        <button key={filter} type="button" aria-pressed={index === 0} className="chip">
          {filter}
        </button>
      ))}
    </div>
  );
}

export function AdminSearch({
  placeholder,
  button = "검색",
  name = "query",
  type = "search",
}: {
  placeholder: string;
  button?: string;
  name?: string;
  // 검색이 아닌 입력(예: 영상 URL 등록)에도 같은 모양을 쓴다.
  type?: "search" | "url";
}) {
  const isSearch = type === "search";

  return (
    // TODO: 검색(또는 등록) 요청 연결
    <form role={isSearch ? "search" : undefined} className={styles.search}>
      <span className={styles.searchField}>
        <Icon name={isSearch ? "search" : "link"} size={16} className={styles.searchIcon} />
        <input
          type={type}
          name={name}
          aria-label={placeholder}
          placeholder={placeholder}
          className="input input-sm"
        />
      </span>
      {/* 검색은 보조 버튼, 등록은 그 구역의 주 버튼으로 둔다. */}
      <button type="submit" className={isSearch ? "btn btn-secondary" : "btn btn-primary"}>
        {!isSearch && <Icon name="plus" size={16} />}
        {button}
      </button>
    </form>
  );
}

export function AdminTable({
  columns,
  rows,
  selectedId,
}: {
  // width는 표 너비에 대한 비율(%)
  columns: { label: string; width: number }[];
  rows: { id: number; cells: ReactNode[] }[];
  // 아래 '선택한 항목' 카드에 보이는 줄. 그 줄을 표에서도 표시한다.
  selectedId?: number;
}) {
  return (
    <div className="table-wrap">
      <table className={`table ${styles.table}`}>
        <colgroup>
          {columns.map((column) => (
            <col key={column.label} style={{ width: `${column.width}%` }} />
          ))}
          <col className={styles.manageCol} />
        </colgroup>
        <thead>
          <tr>
            {[...columns.map((column) => column.label), "관리"].map((label) => (
              <th key={label} scope="col">
                {label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.id} data-selected={row.id === selectedId ? "" : undefined}>
              {row.cells.map((cell, cellIndex) => (
                <td key={cellIndex} className="truncate">
                  {cell}
                </td>
              ))}
              <td>
                {/* TODO: 누르면 아래 '선택한 항목' 상자에 보여 주기 */}
                <button type="button" className="btn btn-sm btn-secondary">
                  보기
                  <Icon name="arrow-right" size={14} strokeWidth={2} />
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

// 꺼졌거나 막힌 상태만 모양을 달리한다. 나머지(공개 중, 활성, 게시 중, 노출 등)는 기본 배지다.
const STATUS_BADGE: Record<string, string> = {
  숨김: "badge badge-outline",
  "이용 제한": "badge badge-danger",
};

// 상태 값을 배지로 보인다. 표의 상태 칸과 '선택한 항목' 카드에 쓴다.
export function AdminStatus({ status }: { status: string }) {
  return <span className={STATUS_BADGE[status] ?? "badge"}>{status}</span>;
}

// 글자만 주면 보조 버튼이다. 저장 같은 주 행동은 primary, 삭제처럼 되돌리기 어려운 행동은 danger로 준다.
type AdminAction = string | { label: string; variant: "primary" | "danger" };

export function AdminDetail({
  title,
  rows,
  actions,
  children,
}: {
  title: string;
  rows: { label?: string; value: ReactNode }[];
  actions: AdminAction[];
  // rows 아래, 버튼 위에 넣을 내용 (예: 상태 선택)
  children?: ReactNode;
}) {
  return (
    <section className={`card card-pad ${styles.detail}`}>
      <div className={styles.detailBody}>
        <h3 className={styles.detailTitle}>{title}</h3>
        <dl className={styles.detailRows}>
          {rows.map((row, index) => (
            <div key={index} className={styles.detailRow}>
              {row.label && <dt>{row.label}</dt>}
              <dd>{row.value}</dd>
            </div>
          ))}
        </dl>
        {children}
      </div>
      {/* TODO: 각 동작 연결 */}
      <div className={styles.detailActions}>
        {actions.map((action) => {
          const label = typeof action === "string" ? action : action.label;
          const variant = typeof action === "string" ? "secondary" : action.variant;

          return (
            <button key={label} type="button" className={`btn btn-${variant}`}>
              {label}
            </button>
          );
        })}
      </div>
    </section>
  );
}

export function AdminNote({ children }: { children: ReactNode }) {
  return (
    <p className={styles.note}>
      <Icon name="info" size={14} strokeWidth={2} className={styles.noteIcon} />
      <span>{children}</span>
    </p>
  );
}
