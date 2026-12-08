"use client";

import { useEffect, useState, type ReactNode } from "react";
import { AdminStatus } from "@/app/admin/components/AdminParts";
import { formatCount, formatDate } from "@/app/admin/_lib/format";
import type {
  AdminMemberActivity,
  AdminMemberActivityCounts,
  MemberActivityKind,
} from "@/app/admin/members/_lib/types";
import styles from "@/app/admin/members/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import type { PageResponse } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

// 선택한 회원이 쓴 글·댓글·평점. [활동 보기]를 눌렀을 때만 만들고, 닫거나 다른 회원을 고르면 없어진다.
// 종류별로 10개씩 본다. 페이지는 이 구역 안에서만 바꾸고, 회원 목록의 페이지(?page=)는 건드리지 않는다.

const PAGE_SIZE = 10;

const KINDS = [
  { slug: "meme-opinion", label: "밈 의견", empty: "작성한 밈 의견이 없어요", count: "memeOpinion" },
  { slug: "meme-comment", label: "밈 댓글", empty: "작성한 밈 댓글이 없어요", count: "memeComment" },
  { slug: "item-question", label: "질문 글", empty: "작성한 질문 글이 없어요", count: "itemQuestion" },
  { slug: "item-recommendation", label: "추천 아이템", empty: "작성한 추천 아이템이 없어요", count: "itemRecommendation" },
  { slug: "item-comment", label: "아이템 댓글", empty: "작성한 아이템 댓글이 없어요", count: "itemComment" },
  { slug: "rating-review", label: "평점 후기", empty: "작성한 평점 후기가 없어요", count: "ratingReview" },
] as const satisfies readonly {
  slug: MemberActivityKind;
  label: string;
  empty: string;
  count: keyof AdminMemberActivityCounts;
}[];

type Kind = (typeof KINDS)[number];

export default function MemberActivities({ memberId }: { memberId: number }) {
  const [counts, setCounts] = useState<AdminMemberActivityCounts | null>(null);
  const [countsFailed, setCountsFailed] = useState(false);
  const [countsAttempt, setCountsAttempt] = useState(0);
  /** 알약을 누르기 전에는 개수가 있는 첫 종류다 */
  const [picked, setPicked] = useState<MemberActivityKind | null>(null);
  const [page, setPage] = useState(0);
  const [list, setList] = useState<PageResponse<AdminMemberActivity> | null>(null);
  const [listFailed, setListFailed] = useState(false);
  const [listAttempt, setListAttempt] = useState(0);
  const [openId, setOpenId] = useState<number | null>(null);

  const kind = KINDS.find((item) => item.slug === picked) ?? (counts ? firstKind(counts) : null);

  useEffect(() => {
    let ignore = false;
    apiFetch<AdminMemberActivityCounts>(`/api/admin/members/${memberId}/activities/counts`).then(
      (loaded) => {
        if (ignore) return;
        setCounts(loaded);
        setCountsFailed(false);
      },
      () => {
        if (!ignore) setCountsFailed(true);
      },
    );
    return () => {
      ignore = true;
    };
  }, [memberId, countsAttempt]);

  useEffect(() => {
    if (!kind || !counts || counts[kind.count] === 0) return;
    let ignore = false;
    apiFetch<PageResponse<AdminMemberActivity>>(
      `/api/admin/members/${memberId}/activities?kind=${kind.slug}&page=${page}&size=${PAGE_SIZE}`,
    ).then(
      (loaded) => {
        if (ignore) return;
        setList(loaded);
        setListFailed(false);
      },
      () => {
        if (!ignore) setListFailed(true);
      },
    );
    return () => {
      ignore = true;
    };
  }, [memberId, kind, counts, page, listAttempt]);

  function choose(next: MemberActivityKind) {
    // 이미 1페이지에 있는 종류를 다시 누르면 목록을 비우지 않는다. 비우면 다시 받지 않아 빈 채로 남는다
    if (next === kind?.slug && page === 0) return;
    setPicked(next);
    setPage(0);
    setOpenId(null);
    setList(null);
    setListFailed(false);
  }

  function movePage(next: number) {
    // 지금 페이지를 다시 누르면 비우지 않는다. 비우면 다시 받지 않아 "불러오는 중..."에 멈춘다
    if (next === page) return;
    setPage(next);
    setOpenId(null);
    setList(null);
    setListFailed(false);
  }

  return (
    <section className={`card card-pad ${styles.activities}`} aria-label="작성한 활동">
      <h3 className={styles.activityTitle}>작성한 활동</h3>
      {countsFailed ? (
        <p className="field-hint">
          활동을 불러오지 못했어요.{" "}
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              // 실패 안내를 먼저 지워 다시 받는 동안 "불러오는 중..."을 보인다(또 실패하면 안내가 다시 뜬다)
              setCountsFailed(false);
              setCountsAttempt((value) => value + 1);
            }}
          >
            다시 시도
          </button>
        </p>
      ) : !counts || !kind ? (
        <p className="field-hint">불러오는 중...</p>
      ) : (
        <>
          <div className="chip-group" role="group" aria-label="활동 종류">
            {KINDS.map((item) => (
              <button
                key={item.slug}
                type="button"
                className="chip chip-sm"
                aria-pressed={item.slug === kind.slug}
                onClick={() => choose(item.slug)}
              >
                {item.label} {formatCount(counts[item.count])}
              </button>
            ))}
          </div>
          {counts[kind.count] === 0 ? (
            <p className="field-hint">{kind.empty}</p>
          ) : listFailed ? (
            <p className="field-hint">
              활동을 불러오지 못했어요.{" "}
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setListFailed(false);
                  setListAttempt((value) => value + 1);
                }}
              >
                다시 시도
              </button>
            </p>
          ) : !list ? (
            <p className="field-hint">불러오는 중...</p>
          ) : (
            <>
              <ul className={styles.activityList}>
                {list.content.map((row) => (
                  <ActivityRow
                    key={row.id}
                    row={row}
                    open={openId === row.id}
                    onToggle={() => setOpenId((current) => (current === row.id ? null : row.id))}
                  />
                ))}
              </ul>
              <ActivityPages page={list.page} totalPages={list.totalPages} onPage={movePage} />
            </>
          )}
        </>
      )}
    </section>
  );
}

function firstKind(counts: AdminMemberActivityCounts): Kind {
  return KINDS.find((item) => counts[item.count] > 0) ?? KINDS[0];
}

/** 제목이 있으면 제목, 없으면 내용의 첫 줄. 한 줄만 보이게 나머지는 CSS로 자른다 */
function preview(row: AdminMemberActivity) {
  const source = row.title && row.title.trim() ? row.title : row.content;
  return source.split(/\r?\n/).find((line) => line.trim()) ?? "";
}

/**
 * 사용자 화면 주소. 밈은 그 문서, 아이템은 질문 글, 평점은 콘텐츠에서 그 후기가 있는 탭이다.
 * /rating/{id} 페이지는 없고, 좋아요 후기는 /rating/{id}/like, 싫어요 후기는 /rating/{id}/dislike에 있다.
 */
function userHref(row: AdminMemberActivity) {
  if (row.kind === "meme-opinion" || row.kind === "meme-comment") {
    return lookupHref(row.targetName, { meme: row.targetId });
  }
  if (row.kind === "rating-review") {
    return `/rating/${row.targetId}/${row.sentiment ?? "like"}`;
  }
  return `/item/${row.targetId}`;
}

function ActivityRow({ row, open, onToggle }: { row: AdminMemberActivity; open: boolean; onToggle: () => void }) {
  return (
    <li className={styles.activityItem}>
      <button type="button" className={styles.activityRow} aria-expanded={open} onClick={onToggle}>
        <span className={styles.activityPlace}>{row.targetName}</span>
        <span className={styles.activityPreview}>{preview(row)}</span>
        <span className={styles.activityDate}>{formatDate(row.createdAt)}</span>
        {row.hidden && <AdminStatus status="숨김" />}
      </button>
      {open && (
        <div className={styles.activityBody}>
          <p>{row.content}</p>
          {row.openable ? (
            <a href={userHref(row)} target="_blank" rel="noopener noreferrer" className="btn btn-secondary btn-sm">
              사용자 화면에서 보기
            </a>
          ) : (
            !row.hidden && <p className="field-hint">글이 숨겨져 있어 사용자 화면에서 볼 수 없어요</p>
          )}
        </div>
      )}
    </li>
  );
}

/** 이 목록만의 페이지. 주소의 page는 회원 목록이 쓰고 있어서 링크로 바꾸지 않는다 */
function ActivityPages({ page, totalPages, onPage }: { page: number; totalPages: number; onPage: (page: number) => void }) {
  if (totalPages <= 1) return null;
  const current = page + 1;
  const start = Math.max(1, Math.min(current - 2, totalPages - 4));
  const end = Math.min(totalPages, start + 4);
  const pages = Array.from({ length: end - start + 1 }, (_, index) => start + index);

  return (
    <nav aria-label="활동 페이지" className={`pagination ${styles.activityPages}`}>
      <PageButton label="이전 페이지" disabled={current <= 1} onClick={() => onPage(page - 1)}>
        <Icon name="chevron-left" size={16} strokeWidth={2} />
      </PageButton>
      {pages.map((number) => (
        <PageButton key={number} current={number === current} onClick={() => onPage(number - 1)}>
          {number}
        </PageButton>
      ))}
      <PageButton label="다음 페이지" disabled={current >= totalPages} onClick={() => onPage(page + 1)}>
        <Icon name="chevron-right" size={16} strokeWidth={2} />
      </PageButton>
    </nav>
  );
}

function PageButton({
  label,
  current = false,
  disabled = false,
  onClick,
  children,
}: {
  label?: string;
  current?: boolean;
  disabled?: boolean;
  onClick: () => void;
  children: ReactNode;
}) {
  if (disabled) {
    return (
      <span aria-label={label} aria-disabled className="pagination-item">
        {children}
      </span>
    );
  }
  return (
    <button
      type="button"
      aria-label={label}
      aria-current={current ? "page" : undefined}
      className="pagination-item"
      onClick={onClick}
    >
      {children}
    </button>
  );
}
