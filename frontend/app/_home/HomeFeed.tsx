import FeedLink from "@/app/feed/_components/FeedLink";
import FeedThumbnail from "@/app/feed/_components/FeedThumbnail";
import { FEED_CLOSED_MESSAGE, toFeedVideo } from "@/app/feed/_lib/format";
import { loadFeeds, loadPlatformLabels, requestTime, type FeedLoad } from "@/app/feed/_lib/load";
import type { FeedVideo } from "@/app/feed/_lib/types";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { renderedAsGuest } from "@/lib/api/viewer";

// 메인페이지의 피드. 롱폼 2개와 숏폼 2개를 한 줄로 보인다. 피드 화면과 같은 목록의 앞부분이다
// (로그인했으면 그 회원에게 맞춘 목록, fetchAsViewer). 영상을 누르면 원래 게시물을 새 탭으로 연다(FeedLink).
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다.

/** 롱폼·숏폼마다 보일 수 */
const COUNT = 2;

export default async function HomeFeed() {
  const asGuest = await renderedAsGuest();
  const [labels, longs, shorts] = await Promise.all([
    loadPlatformLabels(),
    loadFeeds("long", COUNT),
    loadFeeds("short", COUNT),
  ]);

  if (longs.status === "closed" || shorts.status === "closed") {
    return <p className={`b-empty ${styles.blockEmpty}`}>{FEED_CLOSED_MESSAGE}</p>;
  }
  if (longs.status === "failed" && shorts.status === "failed") {
    return <p className={`b-empty ${styles.blockEmpty}`}>피드를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }

  const now = await requestTime();
  // 한쪽만 실패했으면 불러온 쪽만 보인다
  const toVideos = (load: FeedLoad) =>
    load.status === "ok" ? load.feeds.map((feed) => toFeedVideo(feed, labels, now)) : [];
  const longVideos = toVideos(longs);
  const shortVideos = toVideos(shorts);

  if (longVideos.length + shortVideos.length === 0) {
    return <p className={`b-empty ${styles.blockEmpty}`}>아직 보여 줄 영상이 없어요.</p>;
  }

  return (
    <>
      {/* 액세스 토큰 없이 그렸으면, 브라우저에서 로그인을 확인한 뒤 로그인 상태면 그 회원의 목록으로 다시 그린다 */}
      {asGuest && <RefreshAfterReissue />}
      <ul className={styles.feed}>
        {longVideos.map((video) => (
          <li key={video.id}>
            <VideoCard video={video} recordClick={!asGuest} />
          </li>
        ))}
        {shortVideos.map((video) => (
          <li key={video.id}>
            <VideoCard video={video} recordClick={!asGuest} vertical />
          </li>
        ))}
      </ul>
    </>
  );
}

/** 영상 한 칸. 숏폼(vertical)은 채널 이름을 보이지 않는다 */
function VideoCard({ video, recordClick, vertical = false }: { video: FeedVideo; recordClick: boolean; vertical?: boolean }) {
  return (
    <FeedLink feedId={video.id} href={video.sourceUrl} recordClick={recordClick} className={styles.vc}>
      <span className={`b-thumb ${vertical ? "b-thumb-v" : ""} ${styles.vcThumb}`}>
        <FeedThumbnail src={video.thumbnailUrl} />
        <span className={styles.play}>
          <Icon name="play" size={18} />
        </span>
        {video.duration && <span className="b-dur num">{video.duration}</span>}
      </span>
      <h3 className={styles.vcTitle}>{video.title}</h3>
      <div className={`b-meta ${styles.vcMeta}`}>
        <span className="b-plat" data-platform={video.platformSlug}>
          {video.platform}
        </span>
        {!vertical && video.channel && (
          <>
            <span className="b-dot" />
            <span className={styles.vcChannel}>{video.channel}</span>
          </>
        )}
        {video.views && (
          <>
            <span className="b-dot" />
            <span className="num">{video.views}</span>
          </>
        )}
      </div>
    </FeedLink>
  );
}

/** 불러오는 동안 롱폼 2칸 + 숏폼 2칸의 자리를 잡아 둔다 */
export function HomeFeedSkeleton() {
  return (
    <ul aria-hidden="true" className={styles.feed}>
      {[false, false, true, true].map((vertical, index) => (
        <li key={index} className={styles.vc}>
          <span className={`b-thumb ${vertical ? "b-thumb-v" : ""}`} />
          <span className={`b-skel ${styles.vcSkeleton}`} />
        </li>
      ))}
    </ul>
  );
}
