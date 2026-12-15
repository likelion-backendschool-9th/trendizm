import type { Metadata } from "next";
import VideoFeed from "@/app/feed/_components/VideoFeed";

// 트렌드 피드 '전체' 탭. 숏폼 한 줄과 롱폼 격자를 한 화면에 모아 보인다.
// 와이어프레임에는 없던 화면이다. 전에는 /feed가 롱폼 피드(/feed/long)로 넘기기만 했다.

export const metadata: Metadata = {
  title: "트렌드 피드",
};

export default function FeedPage({ searchParams }: PageProps<"/feed">) {
  return <VideoFeed variant="all" searchParams={searchParams} />;
}
