"use client";

import { useEffect, useState, type CSSProperties } from "react";
import styles from "@/app/intro/_components/IntroSlides.module.css";
import Icon from "@/components/Icon";

// 서비스 소개 슬라이드의 미니 화면들. 실제 화면을 흉내 낸 예시이고 데이터는 지어낸 것이다.
// 움직임은 CSS 애니메이션(지연 시간은 --d)으로 하고, 움직임 줄이기 설정이면 처음부터 마지막 장면을 보인다.

/** 이 요소가 나타나는 시각(ms) */
function delay(ms: number): CSSProperties {
  return { "--d": `${ms}ms` } as CSSProperties;
}

function prefersReducedMotion() {
  return typeof window !== "undefined" && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

/** 글자를 한 자씩 쳐 넣는다. 움직임 줄이기면 바로 다 보인다 */
function Typing({ text, speed = 70, start = 300 }: { text: string; speed?: number; start?: number }) {
  // 서버에서 그린 화면과 맞추려고 처음에는 항상 0자로 시작한다
  const [length, setLength] = useState(0);

  useEffect(() => {
    let timer: ReturnType<typeof setInterval> | undefined;
    const begin = setTimeout(() => {
      if (prefersReducedMotion()) {
        setLength(text.length);
        return;
      }
      timer = setInterval(() => {
        setLength((current) => {
          if (current >= text.length && timer) clearInterval(timer);
          return Math.min(text.length, current + 1);
        });
      }, speed);
    }, prefersReducedMotion() ? 0 : start);
    return () => {
      clearTimeout(begin);
      if (timer) clearInterval(timer);
    };
  }, [text, speed, start]);

  return (
    <span>
      {text.slice(0, length)}
      <span className={styles.caret} />
    </span>
  );
}

export function IntroDemo() {
  const chips = ["#챌린지", "#유행어", "#밈", "#요즘 물건", "#숏폼", "#호불호"];
  return (
    <div className={styles.intro}>
      <p className={`${styles.logo} ${styles.in}`} style={delay(100)}>
        trendizm
      </p>
      <div className={styles.chipCloud}>
        {chips.map((chip, i) => (
          <span key={chip} className={`b-chip ${styles.pop}`} style={delay(500 + i * 180)}>
            {chip}
          </span>
        ))}
      </div>
    </div>
  );
}

export function SearchDemo() {
  return (
    <div className={styles.col}>
      <p className={styles.label}>① 모르는 단어를 검색하면</p>
      <div className={styles.searchBar}>
        <Icon name="search" size={16} strokeWidth={2} />
        <Typing text="난리자베스" speed={110} />
      </div>
      <p className={`${styles.label} ${styles.in}`} style={delay(1600)}>
        ② 그 단어가 나온 영상과 사람들이 남긴 뜻이 나와요
      </p>
      <div className={`${styles.card} ${styles.in}`} style={delay(1900)}>
        <div className={styles.media}>
          <span className={styles.thumb}>
            <Icon name="play" size={16} strokeWidth={2} />
          </span>
          <span className={styles.cardSub}>이 단어가 나온 예능 클립 (유튜브)</span>
        </div>
      </div>
      <div className={`${styles.card} ${styles.in}`} style={delay(2400)}>
        <p className={styles.cardTitle}>엄청난 소동이 났다는 뜻의 말장난이에요</p>
        <p className={styles.cardSub}>
          <Icon name="thumb-up" size={12} strokeWidth={2} /> 12명이 동의
        </p>
      </div>
    </div>
  );
}

export function MemeDocDemo() {
  return (
    <div className={styles.col}>
      <p className={styles.label}>① 맞는 뜻이면 동의를 누르고</p>
      <div className={`${styles.card} ${styles.in}`} style={delay(100)}>
        <p className={styles.cardSub}>엄청난 소동이 났다는 뜻의 말장난이에요</p>
        <div className={styles.voteRow}>
          <span className={styles.vote}>
            <Icon name="thumb-up" size={14} strokeWidth={2} />
            동의
          </span>
          <span className={styles.voteCount}>
            <span className={styles.countFrom} style={delay(1000)}>
              12
            </span>
            <span className={styles.countTo} style={delay(1000)}>
              13
            </span>
          </span>
        </div>
      </div>
      <p className={`${styles.label} ${styles.in}`} style={delay(1700)}>
        ② 다른 뜻을 알면 내 의견을 써요
      </p>
      <div className={`${styles.card} ${styles.mine} ${styles.in}`} style={delay(2000)}>
        <span className={`b-tag b-tag-p ${styles.source}`}>내 의견</span>
        <p className={styles.cardSub}>
          <Typing text="회의가 엉망이 됐을 때도 이렇게 말해요" speed={60} start={2300} />
        </p>
      </div>
    </div>
  );
}

export function RankingDemo() {
  const platforms = ["YouTube", "Instagram", "TikTok"];
  const categories = ["챌린지", "음식", "반려동물"];
  const keywords = ["○○ 댄스 챌린지", "편의점 신상 디저트", "고양이 리액션", "출근룩", "캠핑 브이로그"];
  return (
    <div className={styles.col}>
      <div className={styles.tabs}>
        {platforms.map((platform, i) => (
          <span key={platform} className={`${styles.tab} ${i === 2 ? styles.tabOn : ""}`}>
            {platform}
          </span>
        ))}
      </div>
      <div className={styles.tabs}>
        {categories.map((category, i) => (
          <span key={category} className={`b-chip ${i === 0 ? styles.chipOn : ""}`}>
            {category}
          </span>
        ))}
      </div>
      {keywords.map((keyword, i) => (
        <div key={keyword} className={`${styles.rankRow} ${styles.in}`} style={delay(300 + i * 180)}>
          <span className={i < 3 ? styles.rankTop : styles.rankNo}>{i + 1}</span>
          <span>{keyword}</span>
        </div>
      ))}
      <div className={`${styles.links} ${styles.in}`} style={delay(1500)}>
        <span className={styles.label}>관련 링크</span>
        {[0, 1, 2].map((n) => (
          <span key={n} className={styles.thumb}>
            <Icon name="play" size={14} strokeWidth={2} />
          </span>
        ))}
      </div>
    </div>
  );
}

export function RatingDemo() {
  return (
    <div className={styles.col}>
      <div className={`${styles.card} ${styles.in}`} style={delay(100)}>
        <p className={styles.label}>장소 · 전시·팝업</p>
        <p className={styles.cardTitle}>○○ 겨울 팝업스토어</p>
        <div className={styles.ratio}>
          <span className={styles.ratioLike} style={delay(500)} />
          <span className={styles.ratioDislike} style={delay(500)} />
        </div>
        <div className={styles.ratioLabels}>
          <span>좋아요 68%</span>
          <span>싫어요 32%</span>
        </div>
      </div>
      <div className={styles.reasons}>
        <div className={`${styles.reason} ${styles.reasonLike} ${styles.in}`} style={delay(1400)}>
          <span className={styles.reasonHead}>
            <Icon name="thumb-up" size={14} strokeWidth={2} /> 좋아한 사람들 · 4.2
          </span>
          굿즈가 다양해요
        </div>
        <div className={`${styles.reason} ${styles.reasonDislike} ${styles.in}`} style={delay(1800)}>
          <span className={styles.reasonHead}>
            <Icon name="thumb-down" size={14} strokeWidth={2} /> 싫어한 사람들 · 2.1
          </span>
          대기가 너무 길어요
        </div>
      </div>
    </div>
  );
}

export function ItemDemo() {
  return (
    <div className={styles.col}>
      <div className={`${styles.card} ${styles.in}`} style={delay(100)}>
        <p className={styles.label}>질문</p>
        <p className={styles.cardTitle}>요즘 유행하는 키링 어디서 사요?</p>
      </div>
      <div className={`${styles.card} ${styles.indent} ${styles.in}`} style={delay(900)}>
        <p className={styles.label}>추천</p>
        <div className={styles.lockSwap}>
          <span className={styles.locked} style={delay(2600)}>
            <Icon name="lock" size={14} strokeWidth={2} /> 이름·가격·판매처가 가려져 있어요 · 100P로 열기
          </span>
          <span className={`${styles.unlocked} ${styles.in}`} style={delay(2700)}>
            <Icon name="unlock" size={14} strokeWidth={2} /> ○○ 키링 · 9,900원 · 캐릭터 소품샵
          </span>
        </div>
      </div>
    </div>
  );
}

export function ChatDemo() {
  return (
    <div className={styles.chat}>
      <div className={`${styles.bubbleMe} ${styles.in}`} style={delay(100)}>
        엄청 난리 났을 때 쓰는 말 뭐더라?
      </div>
      <div className={`${styles.bubbleBot} ${styles.in}`} style={delay(700)}>
        <span className={styles.typingDots} style={delay(700)}>
          <i />
          <i />
          <i />
        </span>
        <span className={`${styles.answer} ${styles.in}`} style={delay(2000)}>
          ‘난리자베스’를 찾으시는 것 같아요. 엄청난 소동이 났다는 뜻으로 쓰는 말장난이에요.
        </span>
      </div>
      <span className={`b-tag b-tag-p ${styles.botSource} ${styles.in}`} style={delay(2600)}>
        <Icon name="book" size={12} strokeWidth={2} /> 근거: 밈 문서 1개
      </span>
    </div>
  );
}

export function StartDemo() {
  const steps = ["이메일 인증", "닉네임 정하기"];
  const traits = ["20대", "ENFP", "여행", "게임"];
  return (
    <div className={styles.col}>
      {steps.map((step, i) => (
        <div key={step} className={`${styles.step} ${styles.in}`} style={delay(200 + i * 600)}>
          <span className={styles.check}>
            <Icon name="check" size={14} strokeWidth={2.5} />
          </span>
          {step}
        </div>
      ))}
      <p className={`${styles.label} ${styles.in}`} style={delay(1500)}>
        나에게 맞는 정보 고르기 (선택)
      </p>
      <div className={styles.chipCloud}>
        {traits.map((trait, i) => (
          <span key={trait} className={`b-chip ${styles.pick}`} style={delay(1800 + i * 300)}>
            {trait}
          </span>
        ))}
      </div>
    </div>
  );
}
