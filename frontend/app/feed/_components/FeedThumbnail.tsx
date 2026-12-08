"use client";

import { useState } from "react";
import { NO_THUMBNAIL } from "@/app/feed/_lib/format";

// 피드 영상 썸네일. 저장한 파일(/images/feeds/...)이 없거나(null) 불러오지 못하면 기본 그림(notfound.jpg)을 보인다.
// 감싸는 칸(.thumb, .b-thumb)이 크기와 자르기(object-fit)를 정한다. 제목이 바로 아래에 있어 alt는 비운다.
// next/image 대신 <img>를 쓴다(업로드 폴더의 파일이라 빌드할 때 알 수 없다. RankingLinks와 같다).
export default function FeedThumbnail({ src }: { src: string | null }) {
  const [failed, setFailed] = useState(false);

  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      // 서버에서 그린 이미지가 화면 준비(하이드레이션) 전에 실패하면 onError가 불리지 않으므로,
      // 붙을 때 이미 실패한 이미지(불러오기는 끝났는데 크기가 0)인지 한 번 더 본다.
      ref={(img) => {
        if (img?.complete && img.naturalWidth === 0 && img.currentSrc) {
          setFailed(true);
        }
      }}
      src={failed || !src ? NO_THUMBNAIL : src}
      alt=""
      loading="lazy"
      onError={() => setFailed(true)}
    />
  );
}
