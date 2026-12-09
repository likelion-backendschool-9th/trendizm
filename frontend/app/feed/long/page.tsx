import type { Metadata } from "next";
import VideoFeed from "@/app/feed/_components/VideoFeed";

export const metadata: Metadata = {
  title: "롱폼 · 트렌드 피드",
};

// 와이어프레임: 피드 (롱폼)
export default function FeedLongPage({ searchParams }: PageProps<"/feed/long">) {
  return <VideoFeed variant="long" searchParams={searchParams} />;
}
