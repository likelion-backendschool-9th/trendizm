"use client";

import { useSourceUrlForDevice } from "@/lib/sourceAddress";

// 밈 출처 주소를 보는 기기에 맞게 보인다(PC 주소와 모바일 주소가 다른 출처가 있다, lib/sourceAddress.ts).
// link면 새 탭으로 여는 링크, 아니면 https://를 뗀 글자만 보인다(다른 출처 목록처럼 링크 안에 넣는 곳).
export default function SourceAddress({
  url,
  mobileUrl,
  link = false,
}: {
  url: string;
  mobileUrl: string;
  link?: boolean;
}) {
  const shown = useSourceUrlForDevice(url, mobileUrl);
  if (!link) {
    return shown.replace(/^https?:\/\//, "");
  }
  return (
    <a href={shown} target="_blank" rel="noopener noreferrer nofollow">
      {shown}
    </a>
  );
}
