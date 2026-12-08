import { readFile } from "node:fs/promises";
import { join } from "node:path";
import { ImageResponse } from "next/og";

// 링크 미리보기 이미지(1200×630, #242). 디스코드·카톡 등에 사이트 주소를 붙이면 이 그림이 크게 나온다.
// 루트에 두어서 모든 화면이 같은 그림을 쓴다(화면마다 따로 두려면 그 폴더에 opengraph-image를 만든다).
// 요청 때 그리는 경로(빌드 표의 ƒ)다. 글꼴·마크 파일은 서버가 뜬 뒤 처음 한 번만 읽고 다시 쓴다(FILES).
// 파일 경로는 하나씩 적는다. 폴더를 join으로 만들면 standalone 이미지에 그 폴더의 글꼴이 전부 복사된다.
// 마크는 public/assets/logo/mark.svg, 워드마크는 Logo.tsx의 도형(크기·간격 비율도 Logo.tsx와 같다), 글꼴은 사이트와 같은 Pretendard(npm 패키지의 otf), 보라색은 --b-purple과 같은 값이다.

export const alt = "trendizm - 검색해도 안 나오는 밈, 그 출처와 의미를 함께 찾는 서비스";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

const PURPLE = "#6e56f0";
const INK = "#1e1f24";
const INK_2 = "#5b5d68";
const FEATURES = ["밈 검색", "플랫폼 트렌드", "트렌드 피드", "호·불호 평점", "트렌드 아이템"];

/** 워드마크(trendizm 글자) 도형. components/Logo.tsx와 같은 값이다(로고는 글꼴로 다시 쓰지 않는다). i의 점·기둥은 아래 circle·rect */
const WORDMARK_PATHS = [
  "M4.2,1.4v3.2h2.7v2.1H4.2v5.5c0,0.8,0.7,1.5,1.5,1.5h1.1v2H5.3c-1.8,0-3.3-1.5-3.3-3.3V6.7H0.2V4.6h1.8V1.4H4.2z",
  "M13.7,4.7h-1.8C10,4.7,8.5,6.2,8.5,8v7.8h2.3V8.3c0-0.8,0.7-1.5,1.5-1.5h1.4V4.7z",
  "M20.1,13.8c1.5,0,2.8-1,3.2-2.1l1.9,0.8c-0.7,1.7-2.6,3.3-5.1,3.3c-3.1,0-5.6-2.5-5.6-5.6s2.5-5.6,5.6-5.6c2.7,0,4.8,1.9,5.4,4.2l-8.2,3.5C17.9,13.3,18.9,13.8,20.1,13.8z M16.6,10.9l6.4-2.7c-0.6-0.8-1.6-1.5-2.8-1.5c-2,0-3.6,1.6-3.6,3.6C16.5,10.5,16.5,10.7,16.6,10.9z",
  "M36.1,6.8c-0.4-0.7-0.9-1.3-1.6-1.7c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.7,0-3.3,1-4,2.4C27,7.4,26.8,8.2,26.8,9v6.8H29V9.3C29,8,30,6.9,31.3,6.8h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h2.2V9C36.7,8.2,36.5,7.4,36.1,6.8z",
  "M47.4,0.2v4.4h-3.6c-3.1,0-5.6,2.5-5.6,5.6v0c0,3.1,2.5,5.6,5.6,5.6h0.2c3.1,0,5.6-2.5,5.6-5.6v-10H47.4z M44.1,13.6h-0.2c-1.8,0-3.3-1.5-3.3-3.3v0c0-1.8,1.5-3.3,3.3-3.3h3.6v3.3C47.4,12.1,45.9,13.6,44.1,13.6z",
  "M61.2,13.8h5.3v2h-8.6l3.7-9.2h-5.2v-2h8.4L61.2,13.8z",
  "M85.2,6.8c-0.4-0.7-0.9-1.3-1.6-1.7c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.4,0-2.7,0.7-3.5,1.7c-0.3-0.4-0.7-0.7-1.1-1c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.7,0-3.3,1-4,2.4c-0.4,0.7-0.6,1.4-0.6,2.2v6.8h2.2V9.3c0-1.3,1.1-2.4,2.4-2.5h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h0h2.2h0V9.3c0-1.3,1.1-2.4,2.4-2.5h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h2.2V9C85.8,8.2,85.6,7.4,85.2,6.8z",
];
/** Logo.tsx와 같은 비율: 마크 30:20, 워드마크 높이 = 마크 높이 × 0.78(가로:세로 86:16), 사이 간격 = 마크 높이 × 0.23 */
const MARK_HEIGHT = 80;
const MARK_WIDTH = Math.round((MARK_HEIGHT * 30) / 20);
const WORD_HEIGHT = Math.round(MARK_HEIGHT * 0.78);
const LOGO_GAP = Math.round(MARK_HEIGHT * 0.23);

/** 서버가 뜬 뒤 처음 그릴 때 한 번만 읽는다 */
const FILES = Promise.all([
  readFile(join(process.cwd(), "node_modules/pretendard/dist/public/static/Pretendard-Bold.otf")),
  readFile(join(process.cwd(), "node_modules/pretendard/dist/public/static/Pretendard-Medium.otf")),
  readFile(join(process.cwd(), "public/assets/logo/mark.svg")),
]);

export default async function Image() {
  const [bold, medium, mark] = await FILES;
  const markSrc = `data:image/svg+xml;base64,${mark.toString("base64")}`;

  return new ImageResponse(
    (
      <div
        style={{
          width: "100%",
          height: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          padding: "72px 80px",
          background: "#ffffff",
          borderTop: `16px solid ${PURPLE}`,
          fontFamily: "Pretendard",
          color: INK,
        }}
      >
        <div style={{ display: "flex", alignItems: "center", gap: LOGO_GAP }}>
          <img src={markSrc} width={MARK_WIDTH} height={MARK_HEIGHT} alt="" />
          <svg width={Math.round((WORD_HEIGHT * 86) / 16)} height={WORD_HEIGHT} viewBox="0 0 86 16" fill={INK}>
            {WORDMARK_PATHS.map((d) => (
              <path key={d} d={d} />
            ))}
            <circle cx="53.1" cy="1.5" r="1.4" />
            <rect x="51.9" y="4.6" width="2.4" height="11.2" />
          </svg>
        </div>

        <div style={{ display: "flex", flexDirection: "column", gap: 20 }}>
          <span style={{ fontSize: 60, fontWeight: 700, lineHeight: 1.25, letterSpacing: -1.5 }}>
            검색해도 안 나오는 밈,
          </span>
          <span style={{ fontSize: 60, fontWeight: 700, lineHeight: 1.25, letterSpacing: -1.5, color: PURPLE }}>
            그 출처와 의미를 함께
          </span>
        </div>

        <div style={{ display: "flex", gap: 14 }}>
          {FEATURES.map((feature) => (
            <span
              key={feature}
              style={{
                fontSize: 28,
                fontWeight: 500,
                color: INK_2,
                padding: "10px 22px",
                borderRadius: 999,
                background: "#f1eeff",
              }}
            >
              {feature}
            </span>
          ))}
        </div>
      </div>
    ),
    {
      ...size,
      fonts: [
        { name: "Pretendard", data: bold, style: "normal", weight: 700 },
        { name: "Pretendard", data: medium, style: "normal", weight: 500 },
      ],
    },
  );
}
