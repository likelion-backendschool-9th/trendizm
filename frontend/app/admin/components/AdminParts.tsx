import Form from "next/form";
import Link from "next/link";
import type { ReactNode, Ref } from "react";
import styles from "@/app/admin/components/AdminParts.module.css";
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

/** 누르면 주소의 조건을 바꾸는 필터 */
export type AdminFilterLink = { label: string; href: string; current: boolean };

export function AdminFilters({
  label,
  filters,
}: {
  label: string;
  filters: AdminFilterLink[];
}) {
  return (
    <nav aria-label={label} className={`chip-group ${styles.filters}`}>
      {filters.map((filter) => (
        <Link
          key={filter.label}
          href={filter.href}
          aria-current={filter.current ? "true" : undefined}
          className="chip"
        >
          {filter.label}
        </Link>
      ))}
    </nav>
  );
}

// action 주소로 검색어(name)와 hidden 값을 붙여 이동한다.
export function AdminSearch({
  placeholder,
  button = "검색",
  name = "query",
  type = "search",
  action,
  defaultValue,
  hidden = {},
  maxLength,
}: {
  placeholder: string;
  button?: string;
  name?: string;
  // 검색이 아닌 입력(예: 영상 URL 등록)에도 같은 모양을 쓴다.
  type?: "search" | "url";
  action: string;
  /** 지금 검색어 */
  defaultValue?: string;
  /** 검색할 때 함께 유지할 조건. 예: { status: "hidden" } */
  hidden?: Record<string, string>;
  maxLength?: number;
}) {
  const isSearch = type === "search";

  const role = isSearch ? "search" : undefined;
  const fields = (
    <>
      <span className={styles.searchField}>
        <Icon name={isSearch ? "search" : "link"} size={16} className={styles.searchIcon} />
        <input
          type={type}
          name={name}
          aria-label={placeholder}
          placeholder={placeholder}
          defaultValue={defaultValue}
          maxLength={maxLength}
          className="input input-sm"
        />
      </span>
      {/* 검색은 보조 버튼, 등록은 그 구역의 주 버튼으로 둔다. */}
      <button type="submit" className={isSearch ? "btn btn-secondary" : "btn btn-primary"}>
        {!isSearch && <Icon name="plus" size={16} />}
        {button}
      </button>
    </>
  );

  return (
    // 뒤로 가기 등으로 검색어가 바뀌면 입력칸도 새 검색어로 다시 그린다
    <Form key={defaultValue} action={action} role={role} className={styles.search}>
      {Object.entries(hidden).map(([key, value]) => (
        <input key={key} type="hidden" name={key} value={value} />
      ))}
      {fields}
    </Form>
  );
}

export function AdminTable({
  columns,
  rows,
  selectedId,
  onSelect,
}: {
  // width는 표 너비에 대한 비율(%)
  columns: { label: string; width: number }[];
  rows: { id: number; cells: ReactNode[] }[];
  // 아래 '선택한 항목' 카드에 보이는 줄. 그 줄을 표에서도 표시한다.
  selectedId?: number;
  // "보기"를 누르면 불린다.
  onSelect: (id: number) => void;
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
                <button
                  type="button"
                  aria-pressed={row.id === selectedId}
                  className="btn btn-sm btn-secondary"
                  onClick={() => onSelect(row.id)}
                >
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
  비공개: "badge badge-outline",
  "이용 제한": "badge badge-danger",
  "취소 필요": "badge badge-danger",
  "환불 중": "badge badge-outline",
};

// 상태 값을 배지로 보인다. 표의 상태 칸과 '선택한 항목' 카드에 쓴다.
export function AdminStatus({ status }: { status: string }) {
  return <span className={STATUS_BADGE[status] ?? "badge"}>{status}</span>;
}

// 저장 같은 주 행동은 primary, 삭제처럼 되돌리기 어려운 행동은 danger로 준다.
// onClick이 없는 버튼은 아직 연결하지 않은 동작이다. 밈 "수정", 평점 "콘텐츠 편집"처럼 disabled로 꺼 둔다.
type AdminAction = {
  label: string;
  variant?: "primary" | "danger";
  disabled?: boolean;
  onClick?: () => void;
  /** 처리 뒤에 초점을 돌려줄 버튼 */
  buttonRef?: Ref<HTMLButtonElement>;
};

export function AdminDetail({
  title,
  titleRef,
  rows,
  actions,
  children,
}: {
  title: string;
  /** 처리한 항목이 목록에서 빠졌을 때 초점을 받는 제목 */
  titleRef?: Ref<HTMLHeadingElement>;
  rows: { label?: string; value: ReactNode }[];
  actions: AdminAction[];
  // rows 아래, 버튼 위에 넣을 내용 (예: 상태 선택)
  children?: ReactNode;
}) {
  return (
    <section className={`card card-pad ${styles.detail}`}>
      <div className={styles.detailBody}>
        <h3 ref={titleRef} tabIndex={-1} className={styles.detailTitle}>
          {title}
        </h3>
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
      <div className={styles.detailActions}>
        {actions.map((action) => (
          <button
            key={action.label}
            ref={action.buttonRef}
            type="button"
            className={`btn btn-${action.variant ?? "secondary"}`}
            disabled={action.disabled}
            onClick={action.onClick}
          >
            {action.label}
          </button>
        ))}
      </div>
    </section>
  );
}

// 방금 한 처리를 알리는 문구. 읽어 주는 영역이라 비어 있어도 그려 둔다.
export function AdminNotice({ children }: { children: string }) {
  return (
    <p role="status" className={styles.notice}>
      {children}
    </p>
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
