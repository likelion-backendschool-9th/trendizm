"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

// 서버가 그린 최근 등록 밈과 로그인 쿠키가 있는지(signedIn)를 받는다.
// - 쿠키가 없으면(비로그인) 최근 등록 목록을 그대로 보이고 아무것도 부르지 않는다.
// - 쿠키가 있으면 처음부터 빈 칸으로 그리고, 최근 본 밈을 바로 부른다(로그인 확인 /api/auth/me를 따로 부르지 않는다).
//   최근 등록 목록이 잠깐 보였다가 바뀌지 않고, 빈 칸 → 최근 본 밈으로 한 번만 바뀐다.
// - 401·403이면(토큰 만료 뒤 재발급 실패 등) 비로그인으로 보고 최근 등록 목록을 보인다.

const RECENT_PATH = "/api/activity/me/recent-memes?size=3";
const EMPTY_VIEWED = "아직 본 밈이 없어요. 요즘 등록된 밈부터 볼까요?";

export type HomeMeme = {
  id: number;
  word: string;
  title: string | null;
  warned: boolean;
};

type View =
  | { kind: "latest" }
  | { kind: "loading" }
  | { kind: "recent"; memes: HomeMeme[] }
  | { kind: "error" };

export default function HomeLatestMemesView({
  latest,
  failed,
  signedIn,
}: {
  latest: HomeMeme[];
  failed: boolean;
  signedIn: boolean;
}) {
  const [view, setView] = useState<View>(signedIn ? { kind: "loading" } : { kind: "latest" });

  useEffect(() => {
    if (!signedIn) {
      return;
    }
    let active = true;
    apiFetch<HomeMeme[]>(RECENT_PATH, { redirectOnUnauthorized: false }).then(
      (memes) => {
        if (active) setView({ kind: "recent", memes });
      },
      (error: unknown) => {
        if (!active) return;
        // 토큰이 만료됐고 재발급도 안 되면 비로그인으로 보고 최근 등록 목록을 보인다
        if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
          setView({ kind: "latest" });
          return;
        }
        setView({ kind: "error" });
      },
    );
    return () => {
      active = false;
    };
  }, [signedIn]);

  if (view.kind === "loading") {
    // 최근 본 밈은 최대 3개라 3줄 자리를 둔다
    return <MemeBox title="최근 본 밈" busy rows={3} memes={[]} />;
  }
  if (view.kind === "error") {
    return <MemeBox title="최근 본 밈" message="지금은 불러오지 못했어요." memes={[]} />;
  }
  if (view.kind === "recent") {
    if (view.memes.length === 0) {
      if (latest.length === 0) {
        return <EmptyRegistered failed={failed} />;
      }
      return (
        <MemeBox
          title="최근 본 밈"
          message={EMPTY_VIEWED}
          memes={latest.slice(0, 2)}
          more={{ href: "/lookup/recents", label: "최근 등록된 밈 더 보기" }}
        />
      );
    }
    return (
      <MemeBox
        title="최근 본 밈"
        memes={view.memes}
        more={{ href: "/mypage/recent", label: "전체 보기" }}
      />
    );
  }
  if (failed || latest.length === 0) {
    return <EmptyRegistered failed={failed} />;
  }
  return <MemeBox title="최근 등록된 밈" memes={latest} more={{ href: "/lookup/recents", label: "전체 보기" }} />;
}

function EmptyRegistered({ failed }: { failed: boolean }) {
  return (
    <aside className={styles.today} aria-label="최근 등록된 밈">
      <div className={styles.todayHead}>
        <h2 className={styles.todayTitle}>최근 등록된 밈</h2>
      </div>
      <p className={styles.todayNote}>{failed ? "지금은 불러오지 못했어요." : "아직 등록된 밈이 없어요"}</p>
      {!failed && (
        <Link href="/lookup" className="b-more">
          밈 검색 <Icon name="chevron-right" size={16} />
        </Link>
      )}
    </aside>
  );
}

function MemeBox({
  title,
  message,
  memes,
  more,
  busy = false,
  rows = 0,
}: {
  title: string;
  message?: string;
  memes: HomeMeme[];
  more?: { href: string; label: string };
  busy?: boolean;
  rows?: number;
}) {
  return (
    <aside className={styles.today} aria-label={title} aria-busy={busy || undefined}>
      <div className={styles.todayHead}>
        <h2 className={styles.todayTitle}>{title}</h2>
        {more && !busy && (
          <Link href={more.href} className="b-more">
            {more.label} <Icon name="chevron-right" size={16} />
          </Link>
        )}
      </div>
      {message && <p className={styles.todayNote}>{message}</p>}
      <ul className={styles.todayList}>
        {busy
          ? Array.from({ length: rows }, (_, index) => (
              <li key={index} aria-hidden="true">
                <span className={styles.todaySkelTag} />
                <span className={styles.todaySkelLine} />
              </li>
            ))
          : memes.map((meme) => (
              <li key={meme.id}>
                <Link href={lookupHref(meme.word, { meme: meme.id })} className={styles.todayRow}>
                  <span className={`b-tag ${meme.warned ? "b-tag-y" : "b-tag-p"}`}>{meme.warned ? "주의" : "문서"}</span>
                  <span className={styles.todayText}>
                    <b>{meme.word}</b>
                    {meme.title && !meme.warned ? ` ${meme.title}` : null}
                  </span>
                </Link>
              </li>
            ))}
      </ul>
    </aside>
  );
}
