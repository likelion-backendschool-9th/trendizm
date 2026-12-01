import VideoFeed from "@/app/feed/_components/VideoFeed";
import { KEYWORDS, LONG_VIDEOS } from "@/app/feed/_lib/sample";

// 와이어프레임: 피드 (롱폼)
export default function FeedLongPage() {
  return <VideoFeed variant="long" keywords={KEYWORDS} longs={LONG_VIDEOS} />;
}
