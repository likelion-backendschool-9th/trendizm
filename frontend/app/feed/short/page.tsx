import type { Metadata } from "next";
import VideoFeed from "@/app/feed/_components/VideoFeed";
import { KEYWORDS, SHORT_VIDEOS } from "@/app/feed/_lib/sample";

export const metadata: Metadata = {
  title: "숏폼 · 트렌드 피드",
};

// 와이어프레임: 피드 (숏폼)
export default function FeedShortPage() {
  return <VideoFeed variant="short" keywords={KEYWORDS} shorts={SHORT_VIDEOS} />;
}
