"use client";

// 회원 탈퇴 화면(mypage/withdrawal)의 폼. 안내, 비밀번호 확인, 확인 체크를 보이고 탈퇴를 요청한다.
// 탈퇴하면 모든 기기에서 로그아웃되고(BFF가 이 기기의 쿠키를 지운다), 30일 안에는 로그인 화면에서 복구할 수 있다.
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import styles from "@/app/mypage/withdrawal/page.module.css";

const NOTICES = [
  "30일 안에는 로그인해서 계정을 복구할 수 있어요.",
  "30일이 지나면 계정 정보가 삭제되고 복구할 수 없어요.",
  "작성한 글과 댓글은 삭제되지 않고 작성자가 '탈퇴한 회원'으로 표시돼요.",
  "탈퇴하면 모든 기기에서 로그아웃돼요.",
];

/** 탈퇴에 성공한 뒤 보여 주는 화면. 로그아웃된 뒤라서 로그인이 필요한 /mypage 밖에 있다(app/withdrawn) */
const DONE_PATH = "/withdrawn";

export default function WithdrawForm() {
  const [agreed, setAgreed] = useState(false);
  const [error, setError] = useState<string>();
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const password = String(new FormData(event.currentTarget).get("password") ?? "");
    if (!password) {
      setError("비밀번호를 입력해 주세요.");
      return;
    }
    if (!agreed) {
      setError("안내를 확인했다고 체크해 주세요.");
      return;
    }

    setSubmitting(true);
    setError(undefined);
    try {
      await apiFetch("/api/auth/withdraw", { method: "POST", body: { password } });
      // 로그아웃된 상태라 헤더 등 화면 전체를 새로 그리도록 전체 이동한다
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.assign(DONE_PATH);
    } catch (caught) {
      setSubmitting(false);
      setError(caught instanceof ApiError ? caught.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }
  }

  return (
    // 브라우저 기본 말풍선 대신 폼 안에 오류를 띄우려고 noValidate를 쓴다
    <form noValidate onSubmit={handleSubmit} className={`card ${styles.form}`}>
      <ul className={styles.notices}>
        {NOTICES.map((notice) => (
          <li key={notice}>{notice}</li>
        ))}
      </ul>
      <label className={`field ${styles.field}`}>
        <span className="field-label">비밀번호 확인</span>
        <input
          type="password"
          name="password"
          placeholder="현재 비밀번호 입력"
          autoComplete="current-password"
          maxLength={64}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? "withdraw-error" : undefined}
          className="input"
        />
      </label>
      <label className="check">
        <input type="checkbox" checked={agreed} onChange={(event) => setAgreed(event.target.checked)} />
        위 안내를 확인했어요.
      </label>
      {error && (
        <p id="withdraw-error" role="alert" className="field-error">
          {error}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" disabled={submitting} className="btn btn-danger">
          {submitting ? "탈퇴 중..." : "탈퇴하기"}
        </button>
        {/* 취소하면 들어온 곳(개인정보 설정)으로 돌아간다. 탈퇴를 요청하는 동안에는 누를 수 없게 링크 대신 글자만 둔다 */}
        {submitting ? (
          <span className="btn btn-secondary" aria-disabled="true">
            취소
          </span>
        ) : (
          <Link href="/mypage/privacy" className="btn btn-secondary">
            취소
          </Link>
        )}
      </div>
    </form>
  );
}
