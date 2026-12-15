"use client";

import { useState } from "react";
import styles from "@/app/feed/_components/VideoFeed.module.css";
import FeedLink from "@/app/feed/_components/FeedLink";
import FeedThumbnail from "@/app/feed/_components/FeedThumbnail";
import { appendClusterParams } from "@/app/feed/_lib/clusterFilter";
import { FEED_CLOSED_MESSAGE, FEED_NOT_OPEN, toFeedVideo } from "@/app/feed/_lib/format";
import type { FeedCursorPage, FeedKind, FeedVideo, PlatformLabels } from "@/app/feed/_lib/types";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 영상 격자와 '더보기'. 첫 목록은 서버가 그려 넘기고, '더보기'는 브라우저에서 다음 분량을 이어 붙인다(커서 방식).
// 다음 커서가 없으면 '더보기'를 보이지 않는다.

type FeedGridProps = {
  kind: FeedKind;
  /** 서버가 화면 모양으로 바꿔 넘긴 첫 목록 */
  videos: FeedVideo[];
  /** 다음 분량의 커서. null이면 '더보기'가 없다(전체 탭은 늘 null) */
  nextCursor: string | null;
  /** '더보기'로 한 번에 받을 수 */
  pageSize?: number;
  /** '더보기'로 받은 피드의 플랫폼 이름 */
  labels: PlatformLabels;
  /** 로그인했으면 true. 영상을 누르면 클릭을 기록한다(FeedLink) */
  recordClick: boolean;
  /** 전체 탭의 칸 크기를 쓰고 줄 수를 제한한다(숏폼 두 줄, 롱폼 네 줄) */
  preview?: boolean;
  /** 고른 클러스터. '더보기'도 같은 클러스터로 거른다 */
  clusterIds?: readonly number[];
};

export default function FeedGrid({
  kind,
  videos: initialVideos,
  nextCursor: initialCursor,
  pageSize = 12,
  labels,
  recordClick,
  preview = false,
  clusterIds = [],
}: FeedGridProps) {
  const [videos, setVideos] = useState(initialVideos);
  const [cursor, setCursor] = useState(initialCursor);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const isLong = kind === "long";

  async function loadMore() {
    if (!cursor || loading) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const query = appendClusterParams(new URLSearchParams({ type: kind, size: String(pageSize), cursor }), clusterIds);
      const page = await apiFetch<FeedCursorPage>(`/api/feeds?${query}`, { redirectOnUnauthorized: false });
      const now = Date.now();
      // 이미 보이는 영상이 다시 오면 빼고 붙인다(같은 key가 두 번 생기지 않게)
      setVideos((previous) => {
        const shown = new Set(previous.map((video) => video.id));
        return [
          ...previous,
          ...page.content.filter((feed) => !shown.has(feed.id)).map((feed) => toFeedVideo(feed, labels, now)),
        ];
      });
      setCursor(page.nextCursor);
    } catch (caught) {
      setError(
        caught instanceof ApiError && caught.code === FEED_NOT_OPEN
          ? FEED_CLOSED_MESSAGE
          : "영상을 더 불러오지 못했어요. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <>
      <ul
        className={`${styles.grid} ${isLong ? styles.gridLong : styles.gridShort}`}
        data-preview={preview ? "" : undefined}
      >
        {videos.map((video) => (
          <li key={video.id} className={styles.card}>
            <FeedLink feedId={video.id} href={video.sourceUrl} recordClick={recordClick} className={styles.link}>
              <div className={`thumb ${isLong ? "ratio-16x9" : "ratio-9x16"} ${styles.thumb}`}>
                <FeedThumbnail src={video.thumbnailUrl} />
                <span aria-hidden className={styles.play}>
                  <Icon name="play" size={isLong ? 24 : 22} />
                </span>
                <span className={`thumb-label ${styles.platform}`}>{video.platform}</span>
                {video.duration && <span className={`thumb-label ${styles.duration}`}>{video.duration}</span>}
              </div>
              <p className={`clamp-2 ${styles.title}`}>{video.title}</p>
              <p className={`meta ${styles.meta}`}>
                {/* 롱폼: 채널 · 조회 · 게시 시점, 숏폼: 채널 · 조회. 모르는 값은 빼고 잇는다 */}
                {(isLong ? [video.channel, video.views, video.publishedAgo] : [video.channel, video.views])
                  .filter((text): text is string => Boolean(text))
                  .map((text, index) => (
                    <span key={index}>{text}</span>
                  ))}
              </p>
            </FeedLink>
          </li>
        ))}
      </ul>

      {(cursor || error) && (
        <div className={styles.more}>
          {cursor && (
            <button type="button" className="btn btn-soft btn-pill" disabled={loading} onClick={loadMore}>
              {loading ? "불러오는 중…" : "더보기"}
              {!loading && <Icon name="chevron-down" size={16} strokeWidth={2} />}
            </button>
          )}
          {error && (
            <p role="alert" className={styles.moreError}>
              {error}
            </p>
          )}
        </div>
      )}
    </>
  );
}
