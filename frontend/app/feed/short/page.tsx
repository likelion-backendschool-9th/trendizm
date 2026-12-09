import type { Metadata } from "next";
import VideoFeed from "@/app/feed/_components/VideoFeed";

export const metadata: Metadata = {
  title: "숏폼 · 트렌드 피드",
};

// 와이어프레임: 피드 (숏폼)
export default function FeedShortPage({ searchParams }: PageProps<"/feed/short">) {
  return <VideoFeed variant="short" searchParams={searchParams} />;
}
