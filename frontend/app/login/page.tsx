"use client";

import Link from "next/link";
import { useState, useSyncExternalStore, type FormEvent } from "react";
import styles from "@/app/login/page.module.css";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type LoginMember } from "@/lib/api/types";
import { withNext } from "@/lib/nextParam";
import { sameOriginUrl } from "@/lib/safeRedirect";

// 와이어프레임: 로그인 (login). 가운데 좁은 폼이다(styles/components-b.css의 b-authw·b-authbox).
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

/** 비밀번호 변경·재설정(비밀번호 찾기) 후 로그인 화면으로 왔을 때 보여 줄 안내(?changed=password|reset). 탈퇴 후에는 탈퇴 완료 화면(/withdrawn)으로 간다 */
const CHANGED_NOTICES: Record<string, string> = {
  password: "비밀번호가 바뀌었어요. 새 비밀번호로 다시 로그인해 주세요.",
  reset: "새 비밀번호를 저장했어요. 새 비밀번호로 로그인해 주세요.",
};

/**
 * 주소의 ?changed=password|reset을 읽어 안내 문구를 돌려준다. 없으면 빈 문자열.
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

/**
 * 회원가입 링크. 받은 ?next=를 그대로 넘겨, 계정이 없어 가입한 사람도 끝나면 로그인 전에 있던 자리로 돌아오게 한다.
 * 서버에서 그릴 때는 주소창을 모르므로 "/signup"으로 그리고, 브라우저에서 ?next=를 붙인다(useChangedNotice와 같은 방식)
 */
function useSignupHref(): string {
  return useSyncExternalStore(
    () => () => {},
    () => withNext("/signup"),
    () => "/signup",
  );
}

export default function LoginPage() {
  const changedNotice = useChangedNotice();
  const signupHref = useSignupHref();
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
    <main className="b-page b-page-auth">
      <div className="b-authw">
        <div className="b-auth-head">
          <nav aria-label="경로" className="b-crumb">
            <Link href="/">홈</Link>
            <span aria-hidden="true">›</span>
            <span aria-current="page">로그인</span>
          </nav>
          <h1>로그인</h1>
          <p className="b-sub">계정으로 들어가 관심 있는 트렌드를 이어서 확인하세요.</p>
        </div>

        {/* 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다 */}
        <form
          noValidate
          onSubmit={handleSubmit}
          // 복구 안내가 뜬 뒤 입력을 고치면 안내를 닫는다. 남겨 두면 "계정 복구하기"가 고치기 전 값(비밀번호 포함)으로 요청한다
          onChange={() => setRestoreTarget(null)}
          className="b-authbox"
        >
          {changedNotice && !errors.form && !restoreTarget && (
            <p role="status" className="b-note b-note-ok">
              {changedNotice}
            </p>
          )}
          {restoreTarget && (
            <div role="alert" className={`b-note ${styles.restore}`}>
              <p>{restoreTarget.message}</p>
              <div className={styles.restoreActions}>
                <button type="button" onClick={handleRestore} disabled={submitting} className="b-btn b-btn-pri b-btn-sm">
                  {submitting ? "복구 중..." : "계정 복구하기"}
                </button>
                <button
                  type="button"
                  onClick={() => setRestoreTarget(null)}
                  disabled={submitting}
                  className="b-btn b-btn-sec b-btn-sm"
                >
                  취소
                </button>
              </div>
            </div>
          )}
          {errors.form && (
            <p role="alert" className="b-note b-note-err">
              {errors.form}
            </p>
          )}
          {FIELDS.map((field) => {
            const error = errors[field.name];
            const inputId = `login-${field.name}`;
            const errorId = `${field.name}-error`;
            return (
              <div key={field.name} className="b-field">
                <label htmlFor={inputId} className="b-lab">
                  {field.label}
                </label>
                <input
                  id={inputId}
                  type={field.type}
                  name={field.name}
                  placeholder={field.placeholder}
                  autoComplete={field.autoComplete}
                  required
                  aria-invalid={error ? true : undefined}
                  aria-describedby={error ? errorId : undefined}
                  className="b-input"
                />
                {error && (
                  <span id={errorId} className="b-err">
                    {error}
                  </span>
                )}
              </div>
            );
          })}

          <div className="b-toolbar">
            <label className="b-check">
              <input type="checkbox" name="remember" />
              로그인 상태 유지
            </label>
            <Link href="/forgot-password" className="b-sub b-fs-small">
              비밀번호 찾기
            </Link>
          </div>

          <button type="submit" disabled={submitting} className="b-btn b-btn-pri b-btn-lg b-btn-block">
            {submitting ? "로그인 중…" : "로그인"}
          </button>
        </form>

        <p className="b-auth-alt">
          아직 계정이 없나요? <Link href={signupHref}>회원가입</Link>
        </p>
      </div>
    </main>
  );
}
