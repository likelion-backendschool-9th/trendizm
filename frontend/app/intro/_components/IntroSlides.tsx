"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type PointerEvent } from "react";
import styles from "@/app/intro/_components/IntroSlides.module.css";
import {
  ChatDemo,
  IntroDemo,
  ItemDemo,
  MemeDocDemo,
  RankingDemo,
  RatingDemo,
  SearchDemo,
  StartDemo,
} from "@/app/intro/_components/demos";
import Icon from "@/components/Icon";
import { markIntroSeen } from "@/lib/introSeen";

type Slide = {
  title: string;
  description: string;
  /** 그 기능 화면으로 가는 버튼. 없으면 다음 슬라이드로 넘기는 "사용법 보기" 버튼을 둔다(첫 장) */
  link?: { label: string; href: string; prefetch?: false };
  Demo: () => React.ReactNode;
};

// 순서는 처음 온 사람이 따라가기 쉬운 흐름(찾기 → 보기 → 참여 → 가입)이다. 트렌드 피드는 아직 예시 데이터라 넣지 않았다.
const SLIDES: Slide[] = [
  {
    title: "요즘 뜨는 밈과 트렌드를 한곳에서",
    description:
      "모르는 밈의 뜻과 출처를 찾고, 플랫폼마다 뭐가 뜨는지 보고, 요즘 물건을 서로 물어보는 곳이에요.",
    Demo: IntroDemo,
  },
  {
    title: "검색해도 안 나오는 밈, 단어로 찾아요",
    description:
      "모르는 밈 단어를 검색하면 그 말이 나온 영상·게시물과, 다른 사람들이 남긴 뜻을 함께 볼 수 있어요. 그 말을 본 사이트 주소까지 넣으면 더 정확하게 찾아요.",
    link: { label: "밈 검색하기", href: "/lookup?mode=manual" },
    Demo: SearchDemo,
  },
  {
    title: "맞는 뜻에 동의하고, 없으면 내가 써요",
    description:
      "뜻이 맞으면 동의를 누르고, 더 맞는 뜻을 알면 내 의견을 남겨요. 아직 아무도 쓰지 않은 단어도 첫 의견을 쓰면 문서가 만들어져요. 로그인하면 쓸 수 있어요.",
    link: { label: "최근 등록된 문서 보기", href: "/lookup/recents" },
    Demo: MemeDocDemo,
  },
  {
    title: "플랫폼마다 뭐가 뜨는지 한눈에",
    description:
      "유튜브, 인스타그램, 틱톡 같은 플랫폼마다 분야별 인기 키워드를 순위로 모으고, 관련 영상과 게시물도 함께 보여 줘요.",
    link: { label: "트렌드 순위 보기", href: "/ranking" },
    Demo: RankingDemo,
  },
  {
    title: "좋아한 이유와 싫어한 이유를 같이",
    description:
      "미디어, 푸드, 게임, 장소 같은 분야의 화제인 것에 별점과 후기를 남겨요. 목록에서 좋아한 사람과 싫어한 사람의 후기를 나란히 보고, 쪽마다 더 자세히 볼 수 있어요.",
    link: { label: "평점 보러 가기", href: "/rating" },
    Demo: RatingDemo,
  },
  {
    title: "물어보고, 추천받고, 열어 보기",
    description:
      "요즘 유행하는 물건을 질문하면 다른 회원이 추천해 줘요. 100P로 가려진 이름·가격·판매처와 추천 이유를 열어 볼 수 있고, 낸 포인트는 추천한 사람에게 가요.",
    link: { label: "트렌드 아이템 보기", href: "/item" },
    Demo: ItemDemo,
  },
  {
    title: "단어가 기억나지 않으면 챗봇에게",
    description:
      "생각나는 대로 문장으로 물어보면 등록된 밈 문서에서 찾아 답하고, 찾은 문서를 함께 보여 줘요. 밈 검색의 'AI에게 묻기'도 여기로 이어지고, 로그인하면 하루 정해진 횟수만큼 쓸 수 있어요.",
    // 로그인이 필요한 화면이라 로그인 전에 미리 받지 않는다(app/chat/page.tsx)
    link: { label: "챗봇에게 물어보기", href: "/chat", prefetch: false },
    Demo: ChatDemo,
  },
  {
    title: "가입하고 나에게 맞춰 보기",
    description:
      "이메일로 가입한 뒤 연령대, MBTI 같은 정보를 골라 넣을 수 있어요. 넣은 정보는 평점 통계에 반영되고, 넣지 않아도 모든 기능을 쓸 수 있어요.",
    link: { label: "가입하기", href: "/signup" },
    Demo: StartDemo,
  },
];

/** 손가락으로 이만큼(px) 이상 가로로 밀면 넘긴다 */
const SWIPE_MIN = 50;

export default function IntroSlides() {
  // 소개 화면을 열었으면 홈의 안내 알림(app/_components/IntroNotice.tsx)는 더 보이지 않게 한다(#247)
  useEffect(() => {
    markIntroSeen();
  }, []);

  const [index, setIndex] = useState(0);
  const swipeStart = useRef<{ x: number; y: number } | null>(null);
  /** 장마다 있는 큰 버튼("사용법 보기" 또는 "써 보기" 링크) */
  const ctaRef = useRef<HTMLAnchorElement & HTMLButtonElement>(null);
  /** 첫 장 "사용법 보기"로 넘겼으면, 다음 장이 그려진 뒤 그 장의 큰 버튼으로 초점을 옮긴다 */
  const focusCtaNext = useRef(false);

  // 누른 "사용법 보기"(button)가 다음 장에서 링크로 바뀌며 사라지면 초점이 body로 빠진다. 그래서 새 큰 버튼으로 옮긴다
  useEffect(() => {
    if (focusCtaNext.current) {
      focusCtaNext.current = false;
      ctaRef.current?.focus();
    }
  }, [index]);
  const slide = SLIDES[index];
  const last = SLIDES.length - 1;

  // 처음·마지막에서 이전·다음 버튼을 disabled로 막으면 키보드로 누른 뒤 초점이 사라져 ←→ 키도 받지 못한다.
  // 그래서 aria-disabled로 알리기만 하고, 범위를 넘으면 여기서 무시한다(lookup OpinionCard와 같은 방식)
  function go(next: number) {
    setIndex(Math.min(last, Math.max(0, next)));
  }

  // ←→ 키는 창 전체에서 받는다. 섹션에 걸면 초점이 슬라이드 안에 있을 때만 동작하고,
  // Safari는 버튼을 눌러도 초점을 주지 않아 키가 먹지 않는다. /intro에는 입력칸이 없어 창 전체에 걸어도 된다.
  // 보조키(Alt·Cmd·Ctrl·Shift)와 함께 누르면 브라우저의 뒤로 가기 같은 단축키라 건드리지 않는다
  useEffect(() => {
    function onKeyDown(event: KeyboardEvent) {
      if (event.altKey || event.metaKey || event.ctrlKey || event.shiftKey) return;
      if (event.key === "ArrowRight") {
        event.preventDefault();
        setIndex((current) => Math.min(last, current + 1));
      } else if (event.key === "ArrowLeft") {
        event.preventDefault();
        setIndex((current) => Math.max(0, current - 1));
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [last]);

  function onPointerDown(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType !== "mouse") {
      swipeStart.current = { x: event.clientX, y: event.clientY };
    }
  }

  function onPointerUp(event: PointerEvent<HTMLDivElement>) {
    const start = swipeStart.current;
    swipeStart.current = null;
    if (!start) return;
    const dx = event.clientX - start.x;
    const dy = event.clientY - start.y;
    // 세로 스크롤과 헷갈리지 않게 가로로 더 많이 밀었을 때만 넘긴다
    if (Math.abs(dx) >= SWIPE_MIN && Math.abs(dx) > Math.abs(dy)) {
      go(dx < 0 ? index + 1 : index - 1);
    }
  }

  return (
    <section
      className={styles.carousel}
      aria-roledescription="carousel"
      aria-label="서비스 사용법"
    >
      <div
        className={styles.slide}
        role="group"
        aria-roledescription="slide"
        aria-label={`${index + 1} / ${SLIDES.length}: ${slide.title}`}
        onPointerDown={onPointerDown}
        onPointerUp={onPointerUp}
        onPointerCancel={() => (swipeStart.current = null)}
      >
        {/* key로 슬라이드를 바꿀 때마다 미니 화면을 새로 그려 애니메이션을 처음부터 다시 튼다 */}
        <div className={styles.stage} aria-hidden="true" key={index}>
          <slide.Demo />
        </div>
        <div className={styles.text}>
          <p className={styles.count}>
            {index + 1} / {SLIDES.length}
          </p>
          <h2 className={styles.title} aria-live="polite">
            {slide.title}
          </h2>
          <p className={styles.desc}>{slide.description}</p>
          {/* 첫 장은 아직 아무것도 안 봤으니 소개를 끝내지 않고 다음 장으로 넘긴다. 나가는 길은 위의 "건너뛰기"다 */}
          {slide.link ? (
            <Link
              ref={ctaRef}
              href={slide.link.href}
              prefetch={slide.link.prefetch}
              className={`b-btn b-btn-pri ${styles.cta}`}
            >
              {slide.link.label}
              <Icon name="arrow-right" size={16} strokeWidth={2} />
            </Link>
          ) : (
            <button
              ref={ctaRef}
              type="button"
              className={`b-btn b-btn-pri ${styles.cta}`}
              onClick={() => {
                focusCtaNext.current = true;
                go(index + 1);
              }}
            >
              사용법 보기
              <Icon name="arrow-right" size={16} strokeWidth={2} />
            </button>
          )}
        </div>

        <div className={styles.controls}>
          <button
            type="button"
            className="b-btn b-btn-sec b-btn-sm"
            onClick={() => go(index - 1)}
            aria-disabled={index === 0}
            aria-label="이전 슬라이드"
          >
            <Icon name="chevron-left" size={16} strokeWidth={2} />
          </button>
          <div className={styles.pager}>
            {SLIDES.map((item, i) => (
              <button
                key={item.title}
                type="button"
                className={styles.dot}
                aria-label={`${i + 1}번째 슬라이드: ${item.title}`}
                aria-current={i === index ? "true" : undefined}
                onClick={() => go(i)}
              />
            ))}
          </div>
          <button
            type="button"
            className="b-btn b-btn-sec b-btn-sm"
            onClick={() => go(index + 1)}
            aria-disabled={index === last}
            aria-label="다음 슬라이드"
          >
            <Icon name="chevron-right" size={16} strokeWidth={2} />
          </button>
        </div>
      </div>
    </section>
  );
}
