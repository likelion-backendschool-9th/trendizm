"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import styles from "@/app/admin/ranking/_components/RankingTools.module.css";
import type { RankingThumbnailStatus, ThumbnailRefreshState } from "@/app/admin/ranking/_lib/types";
import type { RankingPlatform } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

const STATUS_PATH = "/api/admin/rankings/snapshots-ranked";
/** 진행 중일 때 상태를 다시 묻는 간격 */
const POLL_INTERVAL_MS = 2_000;
/** 썸네일을 찾지 못한 링크를 한 번에 보여 줄 최대 개수 */
const MAX_FAILED = 20;

/** 백엔드 ThumbnailRefreshState의 label */
const STATE_LABEL: Record<ThumbnailRefreshState, string> = {
  IDLE: "실행 전",
  RUNNING: "진행 중",
  COMPLETED: "완료",
  STOPPED: "중단",
  FAILED: "오류",
};

type RankingThumbnailRefreshProps = {
  /** 순위 편집판에서 고른 플랫폼. 이 플랫폼의 썸네일을 받아 오고, 이 플랫폼의 결과만 보인다 */
  platform: RankingPlatform | null;
  /** 진행 중이던 작업이 끝났을 때(완료·중단·오류). 저장된 썸네일이 있을 수 있어 순위를 다시 불러와야 한다 */
  onFinished: () => void;
};

// 순위 관련 링크의 썸네일 받아오기 (POST·GET /api/admin/rankings/snapshots-ranked).
// - 시작(POST ?platform=)하면 서버에서 따로 돌고(몇 분), 화면은 POLL_INTERVAL_MS마다 상태(GET)를 물어 진행 상황을 보인다.
// - 작업은 플랫폼마다 따로 돈다. 한 플랫폼이 진행 중이어도 다른 플랫폼은 시작할 수 있고, 같은 플랫폼만 끝날 때까지 다시 시작하지 않는다.
//   GET은 파이프라인이 있는 플랫폼마다의 상태 목록이라, 한 번 조회로 모든 탭의 진행 상황을 받는다.
//   진행 중인 플랫폼이 하나라도 있으면 계속 묻는다. 다른 관리자가 시작한 작업도 이 화면에 들어오면 이어서 보인다.
// - 파이프라인이 없는 플랫폼(지금은 YouTube·Instagram·TikTok 말고 전부)은 버튼을 꺼 두고 이유를 한 줄로 보인다.
//   GET 목록에 없는 플랫폼이 파이프라인이 없는 플랫폼이다. 목록을 아직 못 받았으면 알 수 없어서 버튼을 켜 두고,
//   그때 누르면 백엔드가 400(RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED)으로 알려 준 문구를 그대로 보인다.
// - 진행 상황·결과·오류는 고른 플랫폼의 것만 보인다. 예: Instagram 결과는 YouTube 탭에서 보이지 않는다.
//   오류도 탭마다 따로 남는다. 한 탭에서 시작·상태 확인을 눌러도 다른 탭의 오류는 지워지지 않는다.
export default function RankingThumbnailRefresh({ platform, onFinished }: RankingThumbnailRefreshProps) {
  // 플랫폼 slug → 서버가 준 그 플랫폼의 마지막 상태. 화면에는 고른 플랫폼의 것만 보인다
  const [results, setResults] = useState<Record<string, RankingThumbnailStatus>>({});
  // 플랫폼 slug → 그 탭의 오류 문구. 오류는 그 요청을 보낸(진행 중이던) 플랫폼 탭에만 남고, 다른 탭의 요청으로 지워지지 않는다
  const [errors, setErrors] = useState<Record<string, string>>({});
  // 들어올 때의 상태 조회처럼 어느 플랫폼의 것인지 모르는 오류. 어느 탭에서나 보인다
  const [commonError, setCommonError] = useState<string | null>(null);
  // 시작 요청을 보내는 중인 플랫폼 slug들
  const [starting, setStarting] = useState<Record<string, true>>({});
  // 상태 목록(GET)을 한 번이라도 받았는지. 받은 뒤에는 목록에 없는 플랫폼을 파이프라인이 없는 것으로 본다
  const [listed, setListed] = useState(false);
  const slug = platform?.slug ?? null;
  // 고른 플랫폼에 썸네일 파이프라인이 없는지. 목록을 받기 전에는 모른다(false)
  const unsupported = listed && slug !== null && !(slug in results);
  // 고른 플랫폼의 마지막 상태. 다른 플랫폼의 것은 보이지 않는다
  const shown = slug ? results[slug] : undefined;
  const running = shown?.state === "RUNNING";
  // 진행 중인 플랫폼이 하나라도 있으면 상태를 계속 묻는다
  const anyRunning = Object.values(results).some((result) => result.state === "RUNNING");

  // 상태 조회 콜백에서 '진행 중이던 플랫폼이 끝났는지'를 볼 때 쓰는 최근 값. 콜백을 그릴 때마다 새로 만들지 않으려고 ref로 둔다
  const resultsRef = useRef(results);
  const onFinishedRef = useRef(onFinished);
  useEffect(() => {
    resultsRef.current = results;
    onFinishedRef.current = onFinished;
  });

  /** key 탭의 오류를 바꾼다. null이면 지운다 */
  const setTabError = useCallback((key: string, message: string | null) => {
    setErrors((prev) => {
      const next = { ...prev };
      if (message === null) {
        delete next[key];
      } else {
        next[key] = message;
      }
      return next;
    });
  }, []);

  // 서버 상태들을 플랫폼별 결과로 기억하고, 받은 플랫폼 탭에 남아 있던 오류(조회 실패 등)는 지운다.
  // 진행 중이던 플랫폼이 이번에 끝났으면 onFinished를 한 번 부른다
  const remember = useCallback(
    (list: RankingThumbnailStatus[]) => {
      const previous = resultsRef.current;
      const finished = list.some(
        (next) => previous[next.platform]?.state === "RUNNING" && next.state !== "RUNNING",
      );
      setResults((prev) => {
        const merged = { ...prev };
        for (const next of list) {
          merged[next.platform] = next;
        }
        return merged;
      });
      for (const next of list) {
        setTabError(next.platform, null);
      }
      if (finished) {
        onFinishedRef.current();
      }
    },
    [setTabError],
  );

  // 들어올 때 한 번: 이미 돌고 있는 작업이나 지난 결과를 보인다
  useEffect(() => {
    let cancelled = false;
    apiFetch<RankingThumbnailStatus[]>(STATUS_PATH)
      .then((list) => {
        if (!cancelled) {
          remember(list);
          setListed(true);
        }
      })
      .catch((caught) => {
        if (!cancelled) {
          setCommonError(errorMessage(caught));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [remember]);

  // 진행 중인 플랫폼이 있으면 상태를 받을 때마다 다음 조회를 예약한다. 조회가 실패하면 멈추고, '상태 확인'을 누르면 다시 이어진다
  useEffect(() => {
    if (!anyRunning) {
      return;
    }
    let cancelled = false;
    const timer = setTimeout(async () => {
      try {
        const list = await apiFetch<RankingThumbnailStatus[]>(STATUS_PATH);
        if (!cancelled) {
          remember(list);
          setListed(true);
        }
      } catch (caught) {
        if (!cancelled) {
          // 진행 중이던 플랫폼마다 그 탭에서 알린다
          for (const result of Object.values(resultsRef.current)) {
            if (result.state === "RUNNING") {
              setTabError(result.platform, errorMessage(caught));
            }
          }
        }
      }
    }, POLL_INTERVAL_MS);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [results, anyRunning, remember, setTabError]);

  async function start() {
    if (!platform || starting[platform.slug] || running || unsupported) {
      return;
    }
    // 이 탭의 오류만 지운다. 다른 탭의 오류는 그대로 둔다
    const key = platform.slug;
    setStarting((prev) => ({ ...prev, [key]: true }));
    setTabError(key, null);
    try {
      const query = new URLSearchParams({ platform: key });
      remember([await apiFetch<RankingThumbnailStatus>(`${STATUS_PATH}?${query}`, { method: "POST" })]);
    } catch (caught) {
      setTabError(key, errorMessage(caught));
    } finally {
      setStarting((prev) => {
        const next = { ...prev };
        delete next[key];
        return next;
      });
    }
  }

  async function check() {
    setCommonError(null);
    if (slug) {
      setTabError(slug, null);
    }
    try {
      remember(await apiFetch<RankingThumbnailStatus[]>(STATUS_PATH));
      setListed(true);
    } catch (caught) {
      if (slug) {
        setTabError(slug, errorMessage(caught));
      } else {
        setCommonError(errorMessage(caught));
      }
    }
  }

  // 첫 단계(파이프라인이 이미지 주소를 찾는 중)에는 백엔드가 결과를 한꺼번에 받아서 처리 수가 0에 머문다.
  // 이때는 진행률을 알 수 없으니 막대를 '진행률 모름' 모양으로 보인다
  const searching = running && shown.processedCount === 0;
  // 이 탭의 오류가 있으면 그것을, 없으면 어느 탭에서나 보이는 오류를 보인다
  const shownError = (slug ? errors[slug] : undefined) ?? commonError;

  return (
    <section className={`card card-pad ${styles.tool}`}>
      <div>
        <h3 className={styles.title}>관련 링크 썸네일 받아오기</h3>
        <p className={styles.desc}>
          고른 플랫폼의 카테고리별 최신 1~10위 링크에서 썸네일을 찾아 저장합니다. 몇 분 걸리고, 이미 받은
          썸네일은 건너뜁니다.
        </p>
      </div>

      <div className={styles.row}>
        <button
          type="button"
          className="btn btn-primary"
          disabled={!platform || Boolean(slug && starting[slug]) || running || unsupported}
          onClick={start}
        >
          <Icon name="image" size={16} />
          {platform ? `${platform.label} 썸네일 받아오기` : "썸네일 받아오기"}
        </button>
        <button type="button" className="btn btn-ghost" onClick={check}>
          <Icon name="refresh" size={16} />
          상태 확인
        </button>
      </div>

      {platform && unsupported && (
        <p className={styles.unsupported}>
          {platform.label}에는 썸네일을 받아 오는 기능이 아직 없습니다.
        </p>
      )}

      {shownError && (
        <p role="alert" className={`notice notice-danger ${styles.message}`}>
          <Icon name="alert" size={18} className={styles.messageIcon} />
          <span>{shownError}</span>
        </p>
      )}

      {platform && shown && shown.state !== "IDLE" && (
        // 2초마다 바뀌는 숫자를 스크린 리더가 매번 읽지 않게, 상태(진행 중 → 완료)가 든 줄만 알린다
        <div className={`panel ${styles.status}`}>
          <p role="status" className={styles.statusHead}>
            <span className={shown.state === "FAILED" ? "badge badge-danger" : "badge badge-ink"}>
              {STATE_LABEL[shown.state]}
            </span>
            <b>{platform.label}</b>
            {shown.message && <span className={styles.statusMessage}>{shown.message}</span>}
          </p>
          {searching ? (
            // aria-valuenow가 없으면 스크린 리더는 진행률을 모르는 막대로 읽는다
            <span className="meter meter-sm" role="progressbar" aria-label="이미지 주소를 찾는 중">
              <span className={`meter-fill ${styles.meterSearching}`} />
            </span>
          ) : (
            <span
              className="meter meter-sm"
              role="progressbar"
              aria-label="처리한 링크"
              aria-valuemin={0}
              aria-valuemax={shown.targetCount}
              aria-valuenow={shown.processedCount}
            >
              <span className="meter-fill" style={{ width: `${progressPercent(shown)}%` }} />
            </span>
          )}
          <p className={`num ${styles.counts}`}>
            처리 {shown.processedCount} / {shown.targetCount} · 저장 {shown.updatedCount} · 건너뜀{" "}
            {shown.skippedCount} · 실패 {shown.failedCount}
          </p>
          {shown.failed.length > 0 && (
            <>
              <p className={styles.messageSub}>썸네일을 찾지 못한 링크 (썸네일은 그대로입니다)</p>
              <ul className={styles.lines}>
                {shown.failed.slice(0, MAX_FAILED).map((link) => (
                  <li key={link.linkId} className="truncate">
                    {/* 게시물 주소는 서버가 만든 https 주소다. 다른 형식이 섞여 있어도 누를 수 없게 글자로만 둔다 */}
                    {link.url}
                  </li>
                ))}
                {shown.failed.length > MAX_FAILED && <li>외 {shown.failed.length - MAX_FAILED}건</li>}
              </ul>
            </>
          )}
        </div>
      )}
    </section>
  );
}

function progressPercent(status: RankingThumbnailStatus): number {
  if (status.targetCount === 0) {
    return status.state === "COMPLETED" ? 100 : 0;
  }
  return Math.min(100, Math.round((status.processedCount / status.targetCount) * 100));
}

function errorMessage(caught: unknown): string {
  return caught instanceof ApiError ? caught.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.";
}
