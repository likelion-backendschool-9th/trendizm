"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition, type ReactNode } from "react";
import { AdminDetail, AdminNotice, AdminStatus, AdminTable } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import { formatCount, formatDate } from "@/app/admin/_lib/format";
import { formatDuration, formatLabel, httpUrl, platformLabel } from "@/app/admin/feeds/_lib/display";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import type { AdminFeed } from "@/app/admin/feeds/_lib/types";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

// 피드 표와 아래 "선택한 피드". 숨김·해제는 확인 팝업만 두고, 처리 뒤 목록과 현황을 다시 받는다.
export default function FeedTable({ feeds, empty }: { feeds: PageResponse<AdminFeed>; empty: ReactNode }) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  const armFocus = useRefreshFocus(refreshing, feeds.content, actionRef, titleRef, emptyRef);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [target, setTarget] = useState<AdminFeed | null>(null);
  const [notice, setNotice] = useState("");
  const detailRef = useRef<HTMLDivElement>(null);
  const selected = feeds.content.find((feed) => feed.id === selectedId) ?? feeds.content[0];

  useEffect(() => {
    if (selectedId !== null) {
      detailRef.current?.scrollIntoView({ block: "nearest" });
    }
  }, [selectedId]);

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

  const link = httpUrl(selected.sourceUrl);

  return (
    <>
      <AdminTable
        columns={[
          { label: "썸네일", width: 10 },
          { label: "제목", width: 26 },
          { label: "플랫폼", width: 12 },
          { label: "형식", width: 10 },
          { label: "게시일", width: 14 },
          { label: "조회수", width: 12 },
          { label: "상태", width: 10 },
        ]}
        rows={feeds.content.map((feed) => ({
          id: feed.id,
          cells: [
            feed.thumbnailUrl ? (
              // 업로드 폴더의 파일이라 next/image 대신 img를 쓴다
              // eslint-disable-next-line @next/next/no-img-element
              <img
                key="thumb"
                src={feed.thumbnailUrl}
                alt=""
                // 64×36으로 보이는데 파일은 평균 140KB쯤이라, 화면 아래 줄은 스크롤할 때 받는다(#246 리뷰)
                loading="lazy"
                decoding="async"
                className={styles.thumb}
              />
            ) : (
              <span key="thumb" className={styles.noThumb}>
                없음
              </span>
            ),
            feed.title,
            platformLabel(feed.platform),
            formatLabel(feed.format),
            feed.publishedAt ? formatDate(feed.publishedAt) : "-",
            feed.viewCount == null ? "-" : formatCount(feed.viewCount),
            <AdminStatus key="status" status={feed.hidden ? "숨김" : "공개"} />,
          ],
        }))}
        selectedId={selected.id}
        onSelect={setSelectedId}
      />
      <Pagination currentPage={toUiPage(feeds.page)} totalPages={feeds.totalPages} />
      <div ref={detailRef}>
        <AdminNotice>{notice}</AdminNotice>
        <AdminDetail
          title="선택한 피드"
          titleRef={titleRef}
          rows={[
            {
              label: "원본 주소",
              value: link ? (
                <a href={link} target="_blank" rel="noopener noreferrer" className={styles.source}>
                  {link}
                </a>
              ) : (
                selected.sourceUrl || "-"
              ),
            },
            { label: "게시자", value: selected.profileName || "-" },
            { label: "길이", value: formatDuration(selected.durationSeconds) },
            {
              label: "클러스터",
              value:
                selected.clusters.length === 0 ? (
                  "없음"
                ) : (
                  <ul className={styles.clusters}>
                    {selected.clusters.map((cluster) => (
                      <li key={`${cluster.name}-${cluster.relevance}`}>
                        <span>{cluster.name}</span>
                        <span className={styles.relevance}>연관도 {cluster.relevance}</span>
                        {!cluster.isPublic && <span className="badge badge-outline">비공개</span>}
                      </li>
                    ))}
                  </ul>
                ),
            },
          ]}
          actions={[
            {
              label: "원본 보기",
              disabled: !link || refreshing,
              onClick: () => {
                if (link) window.open(link, "_blank", "noopener,noreferrer");
              },
            },
            {
              label: selected.hidden ? "숨김 해제" : "숨김",
              disabled: refreshing,
              buttonRef: actionRef,
              onClick: () => setTarget(selected),
            },
          ]}
        />
      </div>
      <VisibilityModal
        api="/api/admin/feeds"
        noun="피드"
        hideHint="회원 피드 목록에서 보이지 않게 돼요."
        target={target}
        describe={(feed) => ({ id: feed.id, hidden: feed.hidden, name: feed.title })}
        onClose={() => setTarget(null)}
        onDone={(feed) => {
          setNotice(
            feed.hidden ? `‘${feed.title}’ 피드의 숨김을 해제했어요.` : `‘${feed.title}’ 피드를 숨겼어요.`,
          );
          armFocus(feed.id);
          startRefresh(() => router.refresh());
        }}
      />
    </>
  );
}
