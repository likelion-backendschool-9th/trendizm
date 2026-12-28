"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import authStyles from "@/app/_components/auth.module.css";
import styles from "@/app/login-check/_components/LoginCheck.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { nextDestination, withNext } from "@/lib/nextParam";

// 로그인 상태를 5초, 10초, 20초 뒤에 다시 확인하고, 그래도 안 되면 멈추고 버튼으로만 확인한다.
// 끝없이 되풀이하지 않는 것은 장애가 길 때 열어 둔 화면들이 서버에 계속 요청하지 않게 하기 위해서다.
// - 확인됨: 원래 화면(?next=)으로 간다.
// - 로그인이 풀림·이용 제한(4xx): 로그인 화면으로 간다.
// - 여전히 확인할 수 없음(5xx, 네트워크 오류): 이 화면에 남는다.

/** 자동으로 다시 확인할 때까지 기다리는 시간(초). 다 쓰면 자동 확인을 멈춘다 */
const DELAYS = [5, 10, 20];

/** 로그인이 필요한 화면(proxy.ts의 isLoginRequired)의 이름. 앞에서부터 찾으므로 하위 화면을 먼저 둔다 */
const SCREENS: [path: RegExp, name: string][] = [
  [/^\/mypage\/saved/, "저장한 콘텐츠"],
  [/^\/mypage\/unlocked/, "열어본 아이템"],
  [/^\/mypage\/points/, "내 포인트"],
  [/^\/mypage\/recent/, "최근 본 밈"],
  [/^\/mypage/, "마이페이지"],
  [/^\/chat/, "AI 챗봇"],
  [/^\/item\/new/, "질문하기"],
  [/^\/lookup\/[^/]+\/new/, "의견 쓰기"],
  [/^\/admin/, "관리자 페이지"],
  [/^\/$/, "홈"],
];

/** 주소의 ?next=가 가리키는 화면의 이름. 서버에서 그릴 때는 주소창을 모르므로 비워 둔다(lib/nextParam.ts와 같은 방식) */
function useDestinationName(): string {
  return useSyncExternalStore(
    () => () => {},
    () => {
      const { pathname } = new URL(nextDestination());
      return SCREENS.find(([path]) => path.test(pathname))?.[1] ?? "요청한 화면";
    },
    () => "",
  );
}

type Progress = {
  checking: boolean;
  /** 지금까지 자동으로 확인한 횟수. 다음에 기다릴 시간(DELAYS)을 고른다 */
  round: number;
  /** 실패한 횟수. 이 화면으로 보낸 /api/auth/session의 실패까지 센다 */
  failures: number;
  /** 다음 자동 확인까지 남은 초 */
  secondsLeft: number;
};

export default function LoginCheck() {
  const destination = useDestinationName();
  const [progress, setProgress] = useState<Progress>({
    checking: false,
    round: 0,
    failures: 1,
    secondsLeft: DELAYS[0],
  });
  const { checking, round, failures, secondsLeft } = progress;
  const stopped = round >= DELAYS.length;

  // 확인하는 동안 "홈으로"를 눌러 떠났으면, 늦게 온 결과로 다른 화면에 보내지 않는다
  const shown = useRef(false);
  useEffect(() => {
    shown.current = true;
    return () => {
      shown.current = false;
    };
  }, []);

  const check = useCallback(async (automatic: boolean) => {
    setProgress((previous) => ({ ...previous, checking: true }));
    let goTo: string;
    try {
      // 액세스 토큰이 없으면 apiFetch가 재발급한다. 다른 탭이 먼저 재발급한 경우도 거기서 처리한다
      await apiFetch("/api/auth/me", { redirectOnUnauthorized: false });
      goTo = nextDestination();
    } catch (error) {
      if (!(error instanceof ApiError) || error.status === 0 || error.status >= 500) {
        setProgress((previous) => {
          const nextRound = automatic ? previous.round + 1 : previous.round;
          return {
            checking: false,
            round: nextRound,
            failures: previous.failures + 1,
            secondsLeft: DELAYS[nextRound] ?? 0,
          };
        });
        return;
      }
      goTo = withNext("/login");
    }
    if (shown.current) {
      // 헤더까지 로그인 상태로 다시 그리도록 전체 이동한다. 뒤로 가기로 이 화면에 돌아오지 않게 방문 기록은 바꿔 쓴다
      window.location.replace(goTo);
    }
  }, []);

  useEffect(() => {
    if (checking || stopped) {
      return;
    }
    // 뒤로 간 탭에서는 타이머가 늦게 돌아서, 횟수를 세지 않고 확인할 시각과 비교한다
    const checkAt = Date.now() + DELAYS[round] * 1000;
    const timer = window.setInterval(() => {
      const left = Math.ceil((checkAt - Date.now()) / 1000);
      if (left > 0) {
        setProgress((previous) => ({ ...previous, secondsLeft: left }));
      } else {
        window.clearInterval(timer);
        void check(true);
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [checking, stopped, round, check]);

  return (
    <>
      <div className={styles.head}>
        <div aria-hidden className={authStyles.symbol}>
          <Icon name={stopped ? "alert" : "refresh"} size={28} strokeWidth={2} />
        </div>
        <div role="status">
          <h1 className={authStyles.title}>{stopped ? "아직 확인하지 못했어요" : "로그인 상태를 확인하고 있어요"}</h1>
          <p className={authStyles.desc}>
            {stopped ? "자동 확인을 멈췄어요." : "서버에 잠시 문제가 생겼어요."}
            <br />
            {stopped
              ? "로그인은 그대로일 수 있으니, 잠시 뒤 다시 시도해 주세요."
              : "이 화면을 열어 두면 확인되는 대로 이동해요."}
          </p>
        </div>
      </div>

      <dl className={`panel ${authStyles.guide} ${styles.rows}`}>
        <div>
          <dt>열려던 화면</dt>
          <dd>{destination}</dd>
        </div>
        <div>
          <dt>{stopped ? "확인 결과" : "다음 확인"}</dt>
          <dd>{checking ? "확인 중…" : stopped ? `${failures}번 모두 실패` : `${secondsLeft}초 뒤`}</dd>
        </div>
      </dl>

      <div className={authStyles.actions}>
        <button
          type="button"
          className="btn btn-primary btn-lg btn-block"
          disabled={checking}
          onClick={() => void check(false)}
        >
          {checking ? "확인 중…" : stopped ? "다시 시도" : "지금 확인하기"}
        </button>
        <Link href="/" className="btn btn-ghost btn-block">
          홈으로
        </Link>
      </div>
    </>
  );
}
