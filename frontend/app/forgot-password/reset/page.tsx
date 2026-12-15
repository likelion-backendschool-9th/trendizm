"use client";

import Link from "next/link";
import { useEffect, useState, useSyncExternalStore, type FormEvent } from "react";
import styles from "@/app/_components/auth.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 비밀번호 찾기 · 새 비밀번호 설정 (forgot-password/reset#token=…). 메일의 링크로 들어온다.
// 토큰은 주소의 # 뒤에 있다. # 뒷부분은 브라우저가 서버로 보내지 않아서 서버 접근 로그에 남지 않는다.
// 링크는 30분 동안 한 번만 쓸 수 있다. 성공하면 모든 기기에서 로그아웃되므로 로그인 화면으로 전체 이동한다.
// 링크가 만료됐거나 이미 썼으면(PASSWORD_RESET_TOKEN_INVALID) 폼 대신 다시 요청하라는 안내를 보여 준다.

type FieldName = "newPassword" | "newPasswordConfirm";
type Errors = Partial<Record<FieldName | "form", string>>;

const FIELDS: { name: FieldName; label: string; placeholder: string }[] = [
  { name: "newPassword", label: "새 비밀번호", placeholder: "새 비밀번호 입력" },
  { name: "newPasswordConfirm", label: "새 비밀번호 확인", placeholder: "새 비밀번호 다시 입력" },
];

const INVALID_LINK = "링크가 만료됐거나 이미 사용됐어요. 비밀번호 찾기를 다시 요청해 주세요.";

/** 주소에서 지운 토큰을 새로고침해도 쓸 수 있게 이 탭에만 잠깐 둔다(sessionStorage, 탭을 닫으면 사라진다) */
const TOKEN_KEY = "passwordResetToken";

function readHashToken(): string {
  return new URLSearchParams(window.location.hash.slice(1)).get("token")?.trim() ?? "";
}

function readSavedToken(): string {
  try {
    return sessionStorage.getItem(TOKEN_KEY) ?? "";
  } catch {
    return "";
  }
}

/**
 * 주소의 #token=을 읽는다(없으면 이 탭에 둔 토큰). useSearchParams 대신 브라우저에서만 읽는다(로그인 화면과 같은 방식).
 * 서버 렌더링에서는 null, 브라우저에서 토큰이 없으면 빈 문자열
 */
function useToken(): string | null {
  const token = useSyncExternalStore(
    () => () => {},
    () => readHashToken() || readSavedToken(),
    () => null,
  );
  // 공용 PC에서 다음 사람이 방문 기록·주소창으로 살아 있는 링크를 다시 열지 못하게 주소에서 토큰을 지운다
  useEffect(() => {
    const fromHash = readHashToken();
    if (!fromHash) {
      return;
    }
    try {
      sessionStorage.setItem(TOKEN_KEY, fromHash);
    } catch {
      // 저장할 수 없는 브라우저면 새로고침할 때 링크를 다시 열어야 한다
    }
    window.history.replaceState(null, "", window.location.pathname);
  }, []);
  return token;
}

function forgetToken() {
  try {
    sessionStorage.removeItem(TOKEN_KEY);
  } catch {
    // 무시
  }
}

/** 가입과 같은 규칙(백엔드 PasswordResetConfirmRequest). 서버도 다시 확인한다 */
function validate(values: Record<FieldName, string>): Errors {
  const errors: Errors = {};
  if (!values.newPassword) {
    errors.newPassword = "새 비밀번호를 입력해 주세요.";
  } else if (values.newPassword.length < 8 || values.newPassword.length > 64) {
    errors.newPassword = "비밀번호는 8자 이상 64자 이하여야 합니다.";
  } else if (new TextEncoder().encode(values.newPassword).length > 72) {
    // 서버 BCrypt 한도(UTF-8 72바이트). 한글은 한 글자가 3바이트
    errors.newPassword = "비밀번호가 너무 깁니다. 한글은 한 글자가 3바이트라 24자까지 쓸 수 있습니다(최대 72바이트).";
  }
  if (!values.newPasswordConfirm) {
    errors.newPasswordConfirm = "새 비밀번호를 한 번 더 입력해 주세요.";
  } else if (values.newPasswordConfirm !== values.newPassword) {
    errors.newPasswordConfirm = "새 비밀번호가 일치하지 않습니다.";
  }
  return errors;
}

export default function ResetPasswordPage() {
  const token = useToken();
  const [errors, setErrors] = useState<Errors>({});
  const [submitting, setSubmitting] = useState(false);
  const [linkInvalid, setLinkInvalid] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting || !token) {
      return;
    }
    const form = new FormData(event.currentTarget);
    const values = {
      newPassword: String(form.get("newPassword") ?? ""),
      newPasswordConfirm: String(form.get("newPasswordConfirm") ?? ""),
    };
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      await apiFetch("/api/auth/password-reset/confirm", {
        method: "POST",
        body: { token, newPassword: values.newPassword },
      });
      // 로그아웃된 상태라 헤더 등 화면 전체를 새로 그리도록 전체 이동한다(router.push는 헤더의 로그인 상태가 남는다)
      forgetToken();
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.assign("/login?changed=reset");
    } catch (error) {
      setSubmitting(false);
      if (!(error instanceof ApiError)) {
        setErrors({ form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." });
      } else if (error.code === "PASSWORD_RESET_TOKEN_INVALID" || error.fieldMessage("token")) {
        forgetToken();
        setLinkInvalid(true);
      } else {
        const newPassword = error.fieldMessage("newPassword");
        setErrors(newPassword ? { newPassword } : { form: error.message });
      }
    }
  }

  // 서버 렌더링 중(토큰을 아직 읽지 않음)에는 제목만 보여 준다
  const showInvalid = linkInvalid || token === "";

  return (
    <main className={styles.page}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <Link href="/login">로그인</Link>
        <Link href="/forgot-password">비밀번호 찾기</Link>
      </nav>
      <h1 className={styles.title}>새 비밀번호 설정</h1>

      {showInvalid ? (
        <>
          <p role="alert" className="notice notice-danger">
            {/* 만료 응답을 받으면 저장한 토큰을 지워 token도 ""가 되므로, 서버가 만료라고 한 경우(linkInvalid)를 먼저 본다 */}
            {linkInvalid ? INVALID_LINK : "링크가 올바르지 않아요. 메일의 링크를 다시 열어 주세요."}
          </p>
          <div className={styles.actions}>
            <Link href="/forgot-password" className="btn btn-primary btn-lg btn-block">
              비밀번호 찾기 다시 하기
            </Link>
          </div>
        </>
      ) : (
        token !== null && (
          <>
            <p className={styles.desc}>
              새 비밀번호를 입력해 주세요. 바꾸면 모든 기기에서 로그아웃되고 새 비밀번호로 다시 로그인해야 합니다.
            </p>
            {/* 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다 */}
            <form noValidate onSubmit={handleSubmit} className={styles.form}>
              {errors.form && (
                <p role="alert" className="notice notice-danger">
                  {errors.form}
                </p>
              )}
              {FIELDS.map((field) => {
                const error = errors[field.name];
                const errorId = `${field.name}-error`;
                return (
                  <label key={field.name} className="field">
                    <span className="field-label">{field.label}</span>
                    <input
                      type="password"
                      name={field.name}
                      placeholder={field.placeholder}
                      autoComplete="new-password"
                      maxLength={64}
                      aria-invalid={error ? true : undefined}
                      aria-describedby={error ? errorId : undefined}
                      className="input"
                    />
                    {error && (
                      <span id={errorId} className="field-error">
                        {error}
                      </span>
                    )}
                  </label>
                );
              })}
              <span className="field-hint">8자 이상 64자 이하로 입력하세요.</span>
              <button type="submit" disabled={submitting} className="btn btn-primary btn-lg btn-block">
                {submitting ? "저장 중..." : "비밀번호 바꾸기"}
              </button>
            </form>
          </>
        )
      )}

      <p className={styles.foot}>
        <Link href="/login" className={styles.textLink}>
          <Icon name="arrow-left" size={14} strokeWidth={2} /> 로그인으로 돌아가기
        </Link>
      </p>
    </main>
  );
}
