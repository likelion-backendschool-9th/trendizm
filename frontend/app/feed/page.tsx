import type { Metadata } from "next";
import VideoFeed from "@/app/feed/_components/VideoFeed";
import { KEYWORDS, LONG_VIDEOS, SHORT_VIDEOS } from "@/app/feed/_lib/sample";

// 트렌드 피드 '전체' 탭. 숏폼 한 줄과 롱폼 격자를 한 화면에 모아 보인다.
// 와이어프레임에는 없던 화면이다. 전에는 /feed가 롱폼 피드(/feed/long)로 넘기기만 했다.

// 전체 탭에서는 숏폼을 두 줄, 롱폼을 네 줄까지만 보인다. 한 줄의 칸 수는 화면 폭에 따라 달라서(VideoFeed.module.css),
// 가장 넓을 때 필요한 만큼 넘기고 넘치는 것은 CSS가 숨긴다. 나머지는 각 탭에서 본다.
/** 숏폼: 최대 7칸 × 2줄 */
const SHORT_PREVIEW_COUNT = 14;
/** 롱폼: 최대 4칸 × 4줄 */
const LONG_PREVIEW_COUNT = 16;

export const metadata: Metadata = {
  title: "트렌드 피드",
};

export default function FeedPage() {
  return (
    <VideoFeed
      variant="all"
      keywords={KEYWORDS}
      shorts={SHORT_VIDEOS.slice(0, SHORT_PREVIEW_COUNT)}
      longs={LONG_VIDEOS.slice(0, LONG_PREVIEW_COUNT)}
    />
  );
}
