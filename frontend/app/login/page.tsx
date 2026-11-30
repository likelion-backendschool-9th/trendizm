"use client";

import Link from "next/link";
import { useState, useSyncExternalStore, type FormEvent } from "react";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type LoginMember } from "@/lib/api/types";
import { sameOriginUrl } from "@/lib/safeRedirect";

// 와이어프레임: 로그인 (login)
// 오류 상태: 필수값 또는 이메일 형식 오류는 해당 입력 필드 아래에 표시한다.
// 로그인에 실패하면(이메일·비밀번호 불일치, 이용 제한 등) 폼 위에 표시한다.
// 탈퇴 처리 중(30일 안)인 계정이면 폼 위에 복구 안내와 "계정 복구하기" 버튼을 보여 준다.

type FieldName = "email" | "password";
type Errors = Partial<Record<FieldName | "form", string>>;

const FIELDS: { name: FieldName; type: string; label: string; placeholder: string; autoComplete: string }[] = [
  {
    name: "email",
    type: "email",
    label: "이메일",
    placeholder: "이메일 주소를 입력하세요",
    autoComplete: "email",
  },
  {
    name: "password",
    type: "password",
    label: "비밀번호",
    placeholder: "비밀번호를 입력하세요",
    autoComplete: "current-password",
  },
];

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * 로그인 후 돌아갈 주소. 같은 사이트 안의 주소만 쓴다(열린 리다이렉트 방지, lib/safeRedirect.ts).
 * useSearchParams 대신 제출 순간에 주소창을 읽는다. 훅을 쓰면 운영 빌드에서 Suspense가 필요하다.
 */
function nextPath(): string {
  const next = new URLSearchParams(window.location.search).get("next");
  return sameOriginUrl(next, window.location.origin);
}

/** 서버에 보내기 전에 입력칸을 검사한다. 메시지는 백엔드 검증 메시지와 같게 둔다 */
function validate(email: string, password: string): Errors {
  const errors: Errors = {};
  if (!email) {
    errors.email = "이메일을 입력해 주세요.";
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = "이메일 형식이 아닙니다.";
  }
  if (!password) {
    errors.password = "비밀번호를 입력해 주세요.";
  }
  return errors;
}

/** 비밀번호 변경·탈퇴 후 로그아웃되어 로그인 화면으로 왔을 때 보여 줄 안내(?changed=…) */
const CHANGED_NOTICES: Record<string, string> = {
  password: "비밀번호가 바뀌었어요. 새 비밀번호로 다시 로그인해 주세요.",
  withdrawn: "탈퇴했어요. 30일 안에 다시 로그인하면 계정을 복구할 수 있어요.",
};

/**
 * 주소의 ?changed=password|withdrawn을 읽어 안내 문구를 돌려준다. 없으면 빈 문자열.
 * useSearchParams는 운영 빌드에서 Suspense가 필요해서, 서버 렌더링에서는 빈 문자열로 두고 브라우저에서만 주소창을 읽는다.
 */
function useChangedNotice(): string {
  return useSyncExternalStore(
    () => () => {},
    () => CHANGED_NOTICES[new URLSearchParams(window.location.search).get("changed") ?? ""] ?? "",
    () => "",
  );
}

/** 탈퇴 처리 중인 계정으로 로그인했을 때 복구 요청에 다시 쓸 값. 화면 메모리에만 두고 저장하지 않는다 */
type RestoreTarget = { email: string; password: string; rememberMe: boolean; message: string };

export default function LoginPage() {
  const changedNotice = useChangedNotice();
  const [errors, setErrors] = useState<Errors>({});
  const [submitting, setSubmitting] = useState(false);
  const [restoreTarget, setRestoreTarget] = useState<RestoreTarget | null>(null);

  async function handleRestore() {
    if (!restoreTarget || submitting) {
      return;
    }
    setSubmitting(true);
    try {
      const { email, password, rememberMe } = restoreTarget;
      await apiFetch<LoginMember>("/api/auth/restore", { method: "POST", body: { email, password, rememberMe } });
      window.location.assign(nextPath());
    } catch (error) {
      setSubmitting(false);
      setRestoreTarget(null);
      setErrors({
        form: error instanceof ApiError ? error.message : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.",
      });
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const form = new FormData(event.currentTarget);
    const email = String(form.get("email") ?? "").trim();
    const password = String(form.get("password") ?? "");
    const rememberMe = form.get("remember") === "on";

    const found = validate(email, password);
    setErrors(found);
    setRestoreTarget(null);
    if (Object.keys(found).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      await apiFetch<LoginMember>("/api/auth/login", {
        method: "POST",
        body: { email, password, rememberMe },
      });
      // 헤더 등 화면 전체가 로그인 상태로 다시 그려지도록 전체 이동한다
      window.location.assign(nextPath());
    } catch (error) {
      setSubmitting(false);
      if (error instanceof ApiError && error.code === "MEMBER_WITHDRAWN_RESTORABLE") {
        setRestoreTarget({ email, password, rememberMe, message: error.message });
      } else if (error instanceof ApiError) {
        const emailError = error.fieldMessage("email");
        const passwordError = error.fieldMessage("password");
        setErrors(
          emailError || passwordError ? { email: emailError, password: passwordError } : { form: error.message },
        );
      } else {
        setErrors({ form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." });
      }
    }
  }

  return (
    <main
      style={{
        width: "100%",
        maxWidth: 552,
        margin: "0 auto",
        padding: "38px 16px 64px",
        background: "#fff",
        color: "#111",
      }}
    >
      <nav aria-label="경로" style={{ fontSize: 12, color: "#555" }}>
        <Link href="/">홈</Link> / 로그인
      </nav>
      <h1 style={{ marginTop: 22, fontSize: 28, fontWeight: 700 }}>로그인</h1>
      <p style={{ marginTop: 14, fontSize: 14, color: "#555" }}>
        계정으로 들어가 관심 있는 트렌드를 이어서 확인하세요.
      </p>

      {/* 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다 */}
      <form
        noValidate
        onSubmit={handleSubmit}
        // 복구 안내가 뜬 뒤 입력을 고치면 안내를 닫는다. 남겨 두면 "계정 복구하기"가 고치기 전 값(비밀번호 포함)으로 요청한다
        onChange={() => setRestoreTarget(null)}
        style={{
          marginTop: 36,
          padding: "30px 32px 32px",
          border: "1px solid #ccc",
        }}
      >
        {changedNotice && !errors.form && !restoreTarget && (
          <p role="status" style={{ marginBottom: 22, fontSize: 13, color: "#1b5e20" }}>
            {changedNotice}
          </p>
        )}
        {restoreTarget && (
          <div role="alert" style={{ marginBottom: 22, padding: "14px 16px", border: "1px solid #999", fontSize: 13 }}>
            <p>{restoreTarget.message}</p>
            <div style={{ display: "flex", gap: 8, marginTop: 12 }}>
              <button
                type="button"
                onClick={handleRestore}
                disabled={submitting}
                style={{
                  height: 36,
                  padding: "0 14px",
                  border: "none",
                  background: "#1b1b1b",
                  color: "#fff",
                  fontSize: 13,
                  fontWeight: 700,
                  cursor: submitting ? "default" : "pointer",
                  opacity: submitting ? 0.6 : 1,
                }}
              >
                {submitting ? "복구 중..." : "계정 복구하기"}
              </button>
              <button
                type="button"
                onClick={() => setRestoreTarget(null)}
                disabled={submitting}
                style={{ height: 36, padding: "0 14px", border: "1px solid #999", background: "#fff", fontSize: 13 }}
              >
                취소
              </button>
            </div>
          </div>
        )}
        {errors.form && (
          <p role="alert" style={{ marginBottom: 22, fontSize: 13, color: "#c62828" }}>
            {errors.form}
          </p>
        )}
        <div style={{ display: "flex", flexDirection: "column", gap: 22 }}>
          {FIELDS.map((field) => {
            const error = errors[field.name];
            const errorId = `${field.name}-error`;
            return (
              <label
                key={field.name}
                style={{
                  display: "flex",
                  flexDirection: "column",
                  gap: 10,
                  fontSize: 15,
                  fontWeight: 700,
                }}
              >
                {field.label}
                <input
                  type={field.type}
                  name={field.name}
                  placeholder={field.placeholder}
                  autoComplete={field.autoComplete}
                  required
                  aria-invalid={error ? true : undefined}
                  aria-describedby={error ? errorId : undefined}
                  style={{
                    height: 52,
                    padding: "0 16px",
                    border: `1px solid ${error ? "#c62828" : "#ccc"}`,
                    borderRadius: 3,
                    fontSize: 14,
                    fontWeight: 400,
                  }}
                />
                {error && (
                  <span id={errorId} style={{ fontSize: 12, fontWeight: 400, color: "#c62828" }}>
                    {error}
                  </span>
                )}
              </label>
            );
          })}
        </div>

        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            marginTop: 26,
            paddingRight: 40,
            fontSize: 13,
          }}
        >
          <label style={{ display: "flex", alignItems: "center", gap: 10 }}>
            <input
              type="checkbox"
              name="remember"
              style={{ width: 16, height: 16 }}
            />
            로그인 상태 유지
          </label>
          <Link href="/forgot-password">비밀번호 찾기</Link>
        </div>

        <button
          type="submit"
          disabled={submitting}
          style={{
            width: "100%",
            height: 52,
            marginTop: 26,
            border: "none",
            background: "#1f1f1f",
            color: "#fff",
            fontSize: 15,
            fontWeight: 700,
            cursor: submitting ? "default" : "pointer",
            opacity: submitting ? 0.6 : 1,
          }}
        >
          {submitting ? "로그인 중…" : "로그인"}
        </button>
      </form>

      <p
        style={{
          marginTop: 60,
          fontSize: 14,
          color: "#555",
          textAlign: "center",
        }}
      >
        아직 계정이 없나요?{" "}
        <Link href="/signup" style={{ marginLeft: 4 }}>
          회원가입
        </Link>
      </p>
    </main>
  );
}
