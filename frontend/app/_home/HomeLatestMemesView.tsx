"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { checkLogin } from "@/lib/api/loginCheck";
import { lookupHref } from "@/lib/lookupLinks";

// 서버가 그린 최근 등록 밈과 로그인 쿠키가 있는지(signedIn)를 받는다.
// - 쿠키가 있으면 처음부터 빈 칸으로 그리고, 최근 본 밈을 바로 부른다(로그인 확인 /api/auth/me를 따로 부르지 않는다).
//   최근 등록 목록이 잠깐 보였다가 바뀌지 않고, 빈 칸 → 최근 본 밈으로 한 번만 바뀐다.
// - 쿠키가 없으면 최근 등록 목록을 먼저 보이고 로그인을 확인한다(lib/api/loginCheck.ts). 액세스 토큰 쿠키는 토큰 수명(30분)이
//   지나면 사라져서, 쉬다 온 회원도 여기로 온다. 리프레시 토큰이 있으면 apiFetch가 재발급하고(헤더와 한 번으로 묶인다)
//   최근 본 밈으로 바꾼다. 진짜 비로그인은 Next 서버가 백엔드를 부르지 않고 바로 null을 줘서 최근 등록 목록이 그대로 남는다.
// - 최근 본 밈을 불러오지 못하면(401·403 포함) 서버가 받아 둔 최근 등록 목록을 보인다.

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
  | { kind: "recent"; memes: HomeMeme[] };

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
    let active = true;
    // 쿠키가 없으면 로그인부터 확인한다(위 설명). 실패하면 최근 등록 목록을 그대로 둔다
    const checked = signedIn
      ? Promise.resolve()
      : checkLogin().then((member) => {
          if (!member) throw new Error("로그인하지 않음");
        });
    checked
      .then(() => apiFetch<HomeMeme[]>(RECENT_PATH, { redirectOnUnauthorized: false }))
      .then(
        (memes) => {
          if (active) setView({ kind: "recent", memes });
        },
        () => {
          // 최근 본 밈을 못 받으면 서버가 받아 둔 최근 등록 목록을 보인다(비로그인으로 그린 화면은 이미 그 목록이다)
          if (active) setView({ kind: "latest" });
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
