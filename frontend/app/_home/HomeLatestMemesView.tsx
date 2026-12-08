"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type LoginMember } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

// 서버가 그린 최근 등록 밈을 받고, 브라우저에서 로그인을 확인한다(SiteHeader의 useLoginMember와 같다).
// 로그인이면 최근 본 밈으로 바꾼다. 바꾸는 동안은 같은 줄 수의 빈 칸을 둬서 아래 구역이 밀리지 않게 한다.
// 로그인 확인이 실패하면(토큰 만료 등) 최근 등록 목록을 그대로 둔다.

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

export default function HomeLatestMemesView({ latest, failed }: { latest: HomeMeme[]; failed: boolean }) {
  const [view, setView] = useState<View>({ kind: "latest" });

  useEffect(() => {
    let active = true;
    apiFetch<LoginMember>("/api/auth/me", { redirectOnUnauthorized: false })
      .then(() => {
        if (!active) return;
        setView({ kind: "loading" });
        return apiFetch<HomeMeme[]>(RECENT_PATH, { redirectOnUnauthorized: false }).then(
          (memes) => {
            if (active) setView({ kind: "recent", memes });
          },
          (error: unknown) => {
            if (!active) return;
            // 그사이 토큰이 만료되면 최근 등록 목록을 그대로 둔다
            if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
              setView({ kind: "latest" });
              return;
            }
            setView({ kind: "error" });
          },
        );
      })
      .catch(() => {
        // 로그인 확인 실패(비로그인, 토큰 만료, 네트워크)는 최근 등록 목록을 유지한다
        if (active) setView({ kind: "latest" });
      });
    return () => {
      active = false;
    };
  }, []);

  if (view.kind === "loading") {
    return <MemeBox title="최근 본 밈" busy rows={latest.length > 0 ? latest.length : 3} memes={[]} />;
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
