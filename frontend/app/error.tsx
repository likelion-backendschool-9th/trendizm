"use client";

import Link from "next/link";
import { useEffect } from "react";
import styles from "@/app/not-found.module.css";
import Logo from "@/components/Logo";

// 화면을 그리다 예상하지 못한 오류가 나면 Next 기본 오류 화면 대신 보인다(헤더·사이드바는 그대로 남는다).
// 404 화면(not-found.tsx)과 같은 모양이라 스타일을 같이 쓴다.
// - 오류 내용은 사용자에게 보이지 않는다. 서버에서 난 오류는 운영에서 digest(서버 로그와 맞춰 볼 번호)만 넘어온다.
// - "다시 시도"는 이 화면 아래를 다시 불러온다. 잠깐 백엔드가 응답하지 않은 경우처럼 일시적인 오류를 위해 둔다.
// - 루트 레이아웃(layout.tsx)에서 난 오류는 여기서 잡히지 않고 global-error.tsx가 보인다.

// 이름을 Error로 지으면 아래 instanceof Error가 전역 Error 대신 이 컴포넌트와 비교돼 항상 거짓이 된다
export default function ErrorPage({ error, retry }: { error: unknown; retry: () => void }) {
  useEffect(() => {
    console.error(error);
  }, [error]);

  const digest = error instanceof Error && "digest" in error ? String(error.digest) : null;

  return (
    <main className={`container ${styles.page}`}>
      <Logo variant="mark" size={48} />
      <h1 className={styles.title}>문제가 생겼어요</h1>
      <p className={styles.desc}>잠시 뒤 다시 시도해 주세요. 계속되면 홈에서 다시 들어와 주세요.</p>
      {digest && <p className={styles.desc}>오류 번호: {digest}</p>}
      <div className={styles.actions}>
        <button type="button" className="btn btn-primary" onClick={() => retry()}>
          다시 시도
        </button>
        <Link href="/" className="btn btn-secondary">
          홈으로
        </Link>
      </div>
    </main>
  );
}
