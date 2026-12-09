"use client";

// 루트 레이아웃(layout.tsx)에서 오류가 나 error.tsx도 그릴 수 없을 때 보인다. 거의 생기지 않는다.
// 루트 레이아웃을 대신하므로 <html>·<body>를 직접 두고, 전역 CSS·글꼴이 없으니 스타일은 여기 안에만 쓴다.
// - 앱 전체가 밝은 테마만 쓰므로(tokens.css의 color-scheme: light) 여기도 <html>에 light를 준다.
//   color-scheme은 <html>에 있어야 배경·글자색까지 따른다.
// - 전역 CSS가 없어 box-sizing이 기본값(content-box)이다. border-box로 두지 않으면 padding만큼 높이가 늘어 스크롤이 생긴다.

export default function GlobalError({ retry }: { error: unknown; retry: () => void }) {
  return (
    <html lang="ko" style={{ colorScheme: "light" }}>
      <body
        style={{
          boxSizing: "border-box",
          margin: 0,
          minHeight: "100dvh",
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          justifyContent: "center",
          gap: 12,
          padding: 24,
          textAlign: "center",
          fontFamily: "system-ui, sans-serif",
        }}
      >
        <title>문제가 생겼어요 | trendizm</title>
        <h1 style={{ margin: 0, fontSize: 24 }}>문제가 생겼어요</h1>
        <p style={{ margin: 0, opacity: 0.7 }}>잠시 뒤 다시 시도해 주세요.</p>
        <div style={{ display: "flex", gap: 8, marginTop: 12 }}>
          <button type="button" onClick={() => retry()} style={{ padding: "8px 16px", cursor: "pointer" }}>
            다시 시도
          </button>
          {/* 루트 레이아웃이 깨진 상태라 클라이언트 이동 대신 전체 이동으로 홈을 다시 불러온다 */}
          {/* eslint-disable-next-line @next/next/no-html-link-for-pages */}
          <a href="/" style={{ padding: "8px 16px" }}>
            홈으로
          </a>
        </div>
      </body>
    </html>
  );
}
