"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import styles from "@/app/_components/auth.module.css";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 와이어프레임: 비밀번호 찾기 · 이메일 입력 (forgot-password)
// 필수값·이메일 형식 오류는 입력 필드 아래에 표시한다.
// 가입 여부를 알 수 없도록, 서버는 계정이 있든 없든 같은 응답(204)을 주고 화면도 같은 발송 안내(/forgot-password/sent)로 간다.
// 1분 안에 다시 요청하거나 하루 횟수를 넘으면(429) 폼 위에 서버 메시지를 보여 준다. 이 제한도 계정 유무와 관계없이 같다.

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

type Errors = { email?: string; form?: string };

/** 서버에 보내기 전에 입력칸을 검사한다. 메시지는 백엔드 검증 메시지와 같게 둔다 */
function validate(email: string): Errors {
  if (!email) {
    return { email: "이메일을 입력해 주세요." };
  }
  if (!EMAIL_PATTERN.test(email)) {
    return { email: "이메일 형식이 아닙니다." };
  }
  return {};
}

export default function ForgotPasswordPage() {
  const router = useRouter();
  const [errors, setErrors] = useState<Errors>({});
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const email = String(new FormData(event.currentTarget).get("email") ?? "").trim();
    const found = validate(email);
    setErrors(found);
    if (Object.keys(found).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      await apiFetch("/api/auth/password-reset", { method: "POST", body: { email } });
      router.push("/forgot-password/sent");
    } catch (error) {
      setSubmitting(false);
      if (error instanceof ApiError) {
        const emailError = error.fieldMessage("email");
        setErrors(emailError ? { email: emailError } : { form: error.message });
      } else {
        setErrors({ form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." });
      }
    }
  }

  return (
    <main className={styles.page}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <Link href="/login">로그인</Link>
        <span aria-current="page">비밀번호 찾기</span>
      </nav>
      <h1 className={styles.title}>비밀번호 찾기</h1>
      <p className={styles.desc}>가입한 이메일로 비밀번호 재설정 링크를 보내드립니다.</p>

      {/* 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다 */}
      <form noValidate onSubmit={handleSubmit} className={styles.form}>
        {errors.form && (
          <p role="alert" className="notice notice-danger">
            {errors.form}
          </p>
        )}
        <label className="field">
          <span className="field-label">가입한 이메일</span>
          <input
            className="input"
            type="email"
            name="email"
            placeholder="이메일 주소를 입력하세요"
            autoComplete="email"
            maxLength={100}
            aria-invalid={errors.email ? true : undefined}
            aria-describedby={errors.email ? "email-error" : "email-hint"}
          />
          {errors.email ? (
            <span id="email-error" className="field-error">
              {errors.email}
            </span>
          ) : (
            <span id="email-hint" className="field-hint">
              계정 유무와 관계없이 동일한 발송 안내를 표시합니다.
            </span>
          )}
        </label>

        <button type="submit" disabled={submitting} className="btn btn-primary btn-lg btn-block">
          {submitting ? "요청 중..." : "재설정 링크 보내기"}
        </button>
      </form>

      <p className={styles.foot}>
        <Link href="/login" className={styles.textLink}>
          <Icon name="arrow-left" size={14} strokeWidth={2} /> 로그인으로 돌아가기
        </Link>
      </p>
    </main>
  );
}
