"use client";

// 마이페이지 > 개인정보 설정의 회원 탈퇴. 버튼을 누르면 안내와 비밀번호 확인 칸을 펼친다.
// 탈퇴하면 모든 기기에서 로그아웃되고(BFF가 이 기기의 쿠키를 지운다), 30일 안에는 로그인 화면에서 복구할 수 있다.
import { useState, type FormEvent } from "react";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

const NOTICES = [
  "30일 안에는 로그인해서 계정을 복구할 수 있어요.",
  "30일이 지나면 계정 정보가 삭제되고 복구할 수 없어요.",
  "작성한 글과 댓글은 삭제되지 않고 작성자가 '알 수 없음'으로 표시돼요.",
  "탈퇴하면 모든 기기에서 로그아웃돼요.",
];

const ERROR_COLOR = "#c62828";

export default function WithdrawSection() {
  const [open, setOpen] = useState(false);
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
      window.location.assign("/login?changed=withdrawn");
    } catch (caught) {
      setSubmitting(false);
      setError(caught instanceof ApiError ? caught.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }
  }

  if (!open) {
    return (
      <button
        type="button"
        onClick={() => setOpen(true)}
        style={{
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          width: "100%",
          height: 58,
          marginTop: 14,
          padding: "0 26px 0 16px",
          border: "1px solid #999",
          background: "#fff",
          fontSize: 14,
          cursor: "pointer",
        }}
      >
        회원 탈퇴
        <span style={{ fontSize: 12, color: "#555" }}>계정 및 데이터 삭제 →</span>
      </button>
    );
  }

  return (
    <form noValidate onSubmit={handleSubmit} style={{ display: "flex", flexDirection: "column", gap: 14, marginTop: 14 }}>
      <ul style={{ margin: 0, paddingLeft: 18, fontSize: 13, color: "#333", lineHeight: 1.7 }}>
        {NOTICES.map((notice) => (
          <li key={notice}>{notice}</li>
        ))}
      </ul>
      <label style={{ display: "flex", flexDirection: "column", gap: 8, fontSize: 14 }}>
        비밀번호 확인
        <input
          type="password"
          name="password"
          placeholder="현재 비밀번호 입력"
          autoComplete="current-password"
          maxLength={64}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? "withdraw-error" : undefined}
          style={{ height: 42, padding: "0 14px", border: "1px solid #999", background: "#f2f2f2", fontSize: 13 }}
        />
      </label>
      <label style={{ display: "flex", alignItems: "center", gap: 8, fontSize: 13 }}>
        <input type="checkbox" checked={agreed} onChange={(event) => setAgreed(event.target.checked)} />
        위 안내를 확인했어요.
      </label>
      {error && (
        <p id="withdraw-error" role="alert" style={{ fontSize: 12, color: ERROR_COLOR }}>
          {error}
        </p>
      )}
      <div style={{ display: "flex", gap: 10 }}>
        <button
          type="submit"
          disabled={submitting}
          style={{
            height: 42,
            padding: "0 18px",
            border: `1px solid ${ERROR_COLOR}`,
            background: "#fff",
            color: ERROR_COLOR,
            fontSize: 13,
            fontWeight: 700,
            cursor: submitting ? "default" : "pointer",
            opacity: submitting ? 0.6 : 1,
          }}
        >
          {submitting ? "탈퇴 중..." : "탈퇴하기"}
        </button>
        <button
          type="button"
          disabled={submitting}
          onClick={() => {
            setOpen(false);
            setAgreed(false);
            setError(undefined);
          }}
          style={{ height: 42, padding: "0 18px", border: "1px solid #999", background: "#fff", fontSize: 13 }}
        >
          취소
        </button>
      </div>
    </form>
  );
}
