"use client";

import { useCallback, useEffect, useState } from "react";
import type { FeedCollectLogLine, FeedCollectProgress } from "@/app/admin/feeds/_lib/types";
import { apiStream } from "@/lib/api/client";
import { readSseEvents } from "@/lib/api/sse";
import { ApiError } from "@/lib/api/types";

// 피드 수집의 상태와 로그를 SSE(GET /api/admin/feeds/status)로 받는다.
// - 서버는 연결할 때마다 이번(마지막) 수집의 로그를 처음부터 보내고 상태를 보낸다. 그래서 다시 연결하면 로그를 이어 붙이지 않고 바꾼다.
// - 서버는 진행 중이 아닌 상태를 보내면 연결을 닫는다. 마지막 상태가 RUNNING인데 닫혔으면 끊긴 것이다.
//   수집은 서버에서 계속 돌고 있으므로 실패로 보이지 않고 다시 연결한다.
// - EventSource 대신 apiStream을 쓴다. 다시 연결할 때 로그인이 만료됐으면(액세스 토큰 30분) 재발급해야 하는데 EventSource는 못 한다.

const STATUS_PATH = "/api/admin/feeds/status";

/** 다시 연결할 때 기다리는 시간. 실패가 이어지면 두 배씩 늘린다 */
const RETRY_MIN_MS = 1_000;
const RETRY_MAX_MS = 30_000;

/**
 * 이 시간 동안 아무것도 오지 않으면 끊긴 것으로 본다. 서버는 보낼 것이 없어도 25초마다 빈 신호를 보낸다.
 * 노트북이 절전했다 깨어나면 브라우저가 끊김을 모른 채 계속 기다릴 수 있다
 */
const SILENCE_LIMIT_MS = 60_000;

/** 4xx지만 기다리면 풀리는 것: 요청 시간 초과, 요청이 너무 많음. 서버 오류처럼 다시 연결한다 */
const RETRYABLE_4XX = [408, 429];

/**
 * - connecting: 연결하는 중, live: 받는 중, retrying: 끊겨서 다시 연결하는 중
 * - ended: 수집 중이 아니라서 서버가 닫음
 * - evicted: 연결이 너무 많아 서버가 이 연결을 닫음. 다시 연결하면 다른 화면이 밀려나므로 사용자가 누를 때만 연결한다
 * - signed-out: 받는 도중에 로그인이 풀림, failed: 요청이 거절됨(권한 없음 등)
 */
export type CollectConnection = "connecting" | "live" | "retrying" | "ended" | "evicted" | "signed-out" | "failed";

export type CollectStream = {
  /** 아직 받지 못했으면 null */
  progress: FeedCollectProgress | null;
  log: FeedCollectLogLine[];
  connection: CollectConnection;
  /** 마지막으로 받은 시각(ms). 받은 적이 없으면 null */
  receivedAt: number | null;
  /** 진행 중이던 수집이 서버가 다시 시작되어 사라졌다 */
  interrupted: boolean;
  /** failed일 때 이유 */
  error: string | null;
};

const INITIAL: CollectStream = {
  progress: null,
  log: [],
  connection: "connecting",
  receivedAt: null,
  interrupted: false,
  error: null,
};

/** 연결을 멈춘 이유 */
type Stop = Pick<CollectStream, "connection" | "error">;

export function useCollectStream() {
  const [stream, setStream] = useState(INITIAL);
  /** 바꾸면 지금 연결을 닫고 새로 연결한다 */
  const [round, setRound] = useState(0);

  useEffect(() => {
    let stopped = false;
    let controller = new AbortController();
    let retryTimer: number | undefined;
    let retryDelay = RETRY_MIN_MS;
    /** 상태를 한 번이라도 받았는지. 화면을 연 직후의 401은 로그인 화면으로 보내고, 보던 중이면 화면을 남긴다(#246 리뷰) */
    let opened = round > 0;

    /** 연결 하나를 열어 끝날 때까지 받는다. 끊겨서 다시 연결해야 하면 null */
    async function receive(): Promise<Stop | null> {
      const connection = new AbortController();
      controller = connection;
      let silenceTimer = window.setTimeout(() => connection.abort(), SILENCE_LIMIT_MS);
      /** 이 연결에서 마지막으로 받은 시각. 연결하지 못했으면 null이고, 화면에는 앞 연결에서 받은 시각을 그대로 둔다 */
      let receivedAt: number | null = null;
      const received = () => {
        receivedAt = Date.now();
        window.clearTimeout(silenceTimer);
        silenceTimer = window.setTimeout(() => connection.abort(), SILENCE_LIMIT_MS);
      };
      /** 연결하고 첫 상태가 올 때까지 모은 로그. 한꺼번에 바꿔서, 다시 연결할 때 로그가 비었다 차오르지 않게 한다 */
      let backlog: FeedCollectLogLine[] | null = [];
      let running = true;

      try {
        const response = await apiStream(STATUS_PATH, {
          signal: connection.signal,
          redirectOnUnauthorized: !opened,
        });
        for await (const { event, data } of readSseEvents(response, connection.signal, received)) {
          if (stopped) break;
          if (event === "log") {
            const { lines } = data as { lines: FeedCollectLogLine[] };
            if (backlog) backlog = backlog.concat(lines);
            else setStream((prev) => ({ ...prev, log: prev.log.concat(lines) }));
          } else if (event === "status") {
            const progress = data as FeedCollectProgress;
            const replaced = backlog;
            backlog = null;
            opened = true;
            retryDelay = RETRY_MIN_MS;
            running = progress.state === "RUNNING";
            setStream((prev) => ({
              progress,
              log: replaced ?? prev.log,
              connection: "live",
              receivedAt,
              interrupted: progress.state === "IDLE" && (prev.interrupted || prev.progress?.state === "RUNNING"),
              error: null,
            }));
          } else if (event === "evicted") {
            return { connection: "evicted", error: null };
          }
        }
        return running ? null : { connection: "ended", error: null };
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
          return { connection: "signed-out", error: null };
        }
        // 그 밖의 4xx는 다시 보내도 같다. 네트워크 오류(0)·서버 오류와 멈춘 연결(AbortError)은 다시 연결한다
        if (
          error instanceof ApiError &&
          error.status >= 400 &&
          error.status < 500 &&
          !RETRYABLE_4XX.includes(error.status)
        ) {
          return { connection: "failed", error: error.message };
        }
        return null;
      } finally {
        window.clearTimeout(silenceTimer);
        if (!stopped) {
          setStream((prev) => (prev.progress ? { ...prev, receivedAt: receivedAt ?? prev.receivedAt } : prev));
        }
      }
    }

    async function follow() {
      while (!stopped) {
        const stop = await receive();
        if (stopped) return;
        if (stop) {
          setStream((prev) => ({ ...prev, ...stop }));
          return;
        }
        setStream((prev) => ({ ...prev, connection: "retrying" }));
        await new Promise<void>((resolve) => {
          retryTimer = window.setTimeout(resolve, retryDelay);
        });
        retryDelay = Math.min(retryDelay * 2, RETRY_MAX_MS);
      }
    }

    void follow();
    return () => {
      stopped = true;
      window.clearTimeout(retryTimer);
      controller.abort();
    };
  }, [round]);

  /** 새로 연결한다 */
  const reconnect = useCallback(() => {
    setStream((prev) => ({ ...prev, connection: "connecting" }));
    setRound((value) => value + 1);
  }, []);

  /** 방금 시작한 수집을 받는다. started는 시작 요청의 응답이다 */
  const begin = useCallback((started: FeedCollectProgress) => {
    setStream({ ...INITIAL, progress: started });
    setRound((value) => value + 1);
  }, []);

  return { ...stream, reconnect, begin };
}
