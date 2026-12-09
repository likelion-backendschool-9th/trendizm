import Image from "next/image";
import styles from "@/components/Logo.module.css";

// trendizm 로고. 마크(그라데이션 사각형 + 흰 꺾은선)와 워드마크(trendizm 글자)로 이뤄진다.
// - 마크: public/assets/logo/mark.svg. 원본 _logo.svg와 같고, 바탕 그라데이션 그림(1DE14165.png)만 파일 안에 넣었다.
// - 워드마크: 원본 _typo.svg의 도형을 그대로 옮겼다. 색은 글자색(currentColor)을 따른다.
// 늘이거나 색을 바꾸지 않는다. 로고 둘레에는 마크 높이의 절반만큼 빈 공간을 둔다.
// 예외: flow를 주면 로고를 감싼 링크에 올렸을 때 마크의 색이 흐르듯 바뀐다(Logo.module.css). 헤더만 쓴다.

type LogoProps = {
  /** full: 마크 + 워드마크(기본), mark: 마크만, word: 워드마크만 */
  variant?: "full" | "mark" | "word";
  /** 마크의 높이(px). 워드마크는 이 값에 맞춰 정해진다. 기본 28 */
  size?: number;
  /** 화면에서 가장 먼저 보이는 로고(헤더)는 true로 미리 불러온다 */
  priority?: boolean;
  /** 로고를 감싼 링크에 올리면 마크 색이 흐르듯 바뀐다. 링크 안에 놓을 때만 쓴다 */
  flow?: boolean;
};

/** 마크 가로:세로 = 30:20 (_logo.svg의 viewBox) */
const MARK_RATIO = 30 / 20;
/** 가로형 로고 원본에서 잰 값: 워드마크 높이 = 마크 높이 × 0.78, 사이 간격 = 마크 높이 × 0.23 */
const WORD_SCALE = 0.78;
const GAP_SCALE = 0.23;
/** 워드마크 가로:세로 = 86:16 */
const WORD_RATIO = 86 / 16;

export default function Logo({ variant = "full", size = 28, priority = false, flow = false }: LogoProps) {
  const wordHeight = variant === "word" ? size : Math.round(size * WORD_SCALE);

  return (
    <span
      role="img"
      aria-label="trendizm"
      style={{ display: "inline-flex", alignItems: "center", gap: Math.round(size * GAP_SCALE), flex: "none" }}
    >
      {variant !== "word" && (
        <span className={styles.mark}>
          <Image
            src="/assets/logo/mark.svg"
            alt=""
            width={Math.round(size * MARK_RATIO)}
            height={size}
            priority={priority}
          />
          {flow && <span aria-hidden="true" className={styles.flow} />}
        </span>
      )}
      {variant !== "mark" && (
        <svg
          width={Math.round(wordHeight * WORD_RATIO)}
          height={wordHeight}
          viewBox="0 0 86 16"
          fill="currentColor"
          aria-hidden="true"
          focusable="false"
        >
          <path d="M4.2,1.4v3.2h2.7v2.1H4.2v5.5c0,0.8,0.7,1.5,1.5,1.5h1.1v2H5.3c-1.8,0-3.3-1.5-3.3-3.3V6.7H0.2V4.6h1.8V1.4H4.2z" />
          <path d="M13.7,4.7h-1.8C10,4.7,8.5,6.2,8.5,8v7.8h2.3V8.3c0-0.8,0.7-1.5,1.5-1.5h1.4V4.7z" />
          <path d="M20.1,13.8c1.5,0,2.8-1,3.2-2.1l1.9,0.8c-0.7,1.7-2.6,3.3-5.1,3.3c-3.1,0-5.6-2.5-5.6-5.6s2.5-5.6,5.6-5.6c2.7,0,4.8,1.9,5.4,4.2l-8.2,3.5C17.9,13.3,18.9,13.8,20.1,13.8z M16.6,10.9l6.4-2.7c-0.6-0.8-1.6-1.5-2.8-1.5c-2,0-3.6,1.6-3.6,3.6C16.5,10.5,16.5,10.7,16.6,10.9z" />
          <path d="M36.1,6.8c-0.4-0.7-0.9-1.3-1.6-1.7c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.7,0-3.3,1-4,2.4C27,7.4,26.8,8.2,26.8,9v6.8H29V9.3C29,8,30,6.9,31.3,6.8h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h2.2V9C36.7,8.2,36.5,7.4,36.1,6.8z" />
          <path d="M47.4,0.2v4.4h-3.6c-3.1,0-5.6,2.5-5.6,5.6v0c0,3.1,2.5,5.6,5.6,5.6h0.2c3.1,0,5.6-2.5,5.6-5.6v-10H47.4z M44.1,13.6h-0.2c-1.8,0-3.3-1.5-3.3-3.3v0c0-1.8,1.5-3.3,3.3-3.3h3.6v3.3C47.4,12.1,45.9,13.6,44.1,13.6z" />
          <circle cx="53.1" cy="1.5" r="1.4" />
          <rect x="51.9" y="4.6" width="2.4" height="11.2" />
          <path d="M61.2,13.8h5.3v2h-8.6l3.7-9.2h-5.2v-2h8.4L61.2,13.8z" />
          <path d="M85.2,6.8c-0.4-0.7-0.9-1.3-1.6-1.7c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.4,0-2.7,0.7-3.5,1.7c-0.3-0.4-0.7-0.7-1.1-1c-0.7-0.4-1.5-0.7-2.4-0.7h-0.7c-1.7,0-3.3,1-4,2.4c-0.4,0.7-0.6,1.4-0.6,2.2v6.8h2.2V9.3c0-1.3,1.1-2.4,2.4-2.5h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h0h2.2h0V9.3c0-1.3,1.1-2.4,2.4-2.5h0.8c1.3,0.1,2.4,1.2,2.4,2.5v6.5h2.2V9C85.8,8.2,85.6,7.4,85.2,6.8z" />
        </svg>
      )}
    </span>
  );
}
