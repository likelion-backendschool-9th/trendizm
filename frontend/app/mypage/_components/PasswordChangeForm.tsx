"use client";

// 마이페이지 > 개인정보 설정의 비밀번호 변경 폼.
// 성공하면 모든 기기에서 로그아웃되므로(서버가 재발급을 막고, BFF가 이 기기의 쿠키를 지운다) 로그인 화면으로 보낸다.
import { useState, type FormEvent } from "react";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type FieldName = "currentPassword" | "newPassword" | "newPasswordConfirm";
type Errors = Partial<Record<FieldName | "form", string>>;

const FIELDS: { name: FieldName; label: string; placeholder: string; autoComplete: string }[] = [
  { name: "currentPassword", label: "현재 비밀번호", placeholder: "현재 비밀번호 입력", autoComplete: "current-password" },
  { name: "newPassword", label: "새 비밀번호", placeholder: "새 비밀번호 입력", autoComplete: "new-password" },
  {
    name: "newPasswordConfirm",
    label: "새 비밀번호 확인",
    placeholder: "새 비밀번호 다시 입력",
    autoComplete: "new-password",
  },
];

/** 가입과 같은 규칙(백엔드 ChangePasswordRequest). 서버도 다시 확인한다 */
function validate(values: Record<FieldName, string>): Errors {
  const errors: Errors = {};
  if (!values.currentPassword) {
    errors.currentPassword = "현재 비밀번호를 입력해 주세요.";
  }
  if (!values.newPassword) {
    errors.newPassword = "새 비밀번호를 입력해 주세요.";
  } else if (values.newPassword.length < 8 || values.newPassword.length > 64) {
    errors.newPassword = "비밀번호는 8자 이상 64자 이하여야 합니다.";
  } else if (new TextEncoder().encode(values.newPassword).length > 72) {
    // 서버 BCrypt 한도(UTF-8 72바이트). 한글은 한 글자가 3바이트
    errors.newPassword = "비밀번호가 너무 깁니다. 한글은 한 글자가 3바이트라 24자까지 쓸 수 있습니다(최대 72바이트).";
  } else if (values.newPassword === values.currentPassword) {
    errors.newPassword = "새 비밀번호가 현재 비밀번호와 같습니다.";
  }
  if (!values.newPasswordConfirm) {
    errors.newPasswordConfirm = "새 비밀번호를 한 번 더 입력해 주세요.";
  } else if (values.newPasswordConfirm !== values.newPassword) {
    errors.newPasswordConfirm = "새 비밀번호가 일치하지 않습니다.";
  }
  return errors;
}

/** 서버 오류를 입력칸 오류로 바꾼다. 해당 칸이 없는 오류는 폼 위에 보여 준다 */
function toErrors(error: unknown): Errors {
  if (!(error instanceof ApiError)) {
    return { form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." };
  }
  if (error.code === "WRONG_CURRENT_PASSWORD") {
    return { currentPassword: error.message };
  }
  if (error.code === "SAME_AS_CURRENT_PASSWORD") {
    return { newPassword: error.message };
  }
  const currentPassword = error.fieldMessage("currentPassword");
  const newPassword = error.fieldMessage("newPassword");
  if (currentPassword || newPassword) {
    return { currentPassword, newPassword };
  }
  return { form: error.message };
}

export default function PasswordChangeForm() {
  const [errors, setErrors] = useState<Errors>({});
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const form = new FormData(event.currentTarget);
    const values = {
      currentPassword: String(form.get("currentPassword") ?? ""),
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
      await apiFetch("/api/auth/password", {
        method: "PATCH",
        body: { currentPassword: values.currentPassword, newPassword: values.newPassword },
      });
      // 로그아웃된 상태라 헤더 등 화면 전체를 새로 그리도록 전체 이동한다(router.push는 헤더의 로그인 상태가 남는다)
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.assign("/login?changed=password");
    } catch (error) {
      setSubmitting(false);
      setErrors(toErrors(error));
    }
  }

  return (
    // 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다
    <form noValidate onSubmit={handleSubmit} style={{ display: "flex", flexDirection: "column", gap: 18, marginTop: 14 }}>
      {errors.form && (
        <p role="alert" style={{ fontSize: 13, color: "#c62828" }}>
          {errors.form}
        </p>
      )}
      {FIELDS.map((field) => {
        const error = errors[field.name];
        const errorId = `${field.name}-error`;
        return (
          <label key={field.name} style={{ display: "flex", flexDirection: "column", gap: 8, fontSize: 14 }}>
            {field.label}
            <input
              type="password"
              name={field.name}
              placeholder={field.placeholder}
              autoComplete={field.autoComplete}
              maxLength={64}
              aria-invalid={error ? true : undefined}
              aria-describedby={error ? errorId : undefined}
              style={{
                height: 42,
                padding: "0 14px",
                border: `1px solid ${error ? "#c62828" : "#999"}`,
                background: "#f2f2f2",
                fontSize: 13,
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
      <p style={{ fontSize: 12, color: "#555" }}>
        8자 이상 64자 이하로 입력하세요. 변경하면 모든 기기에서 로그아웃되고 다시 로그인해야 합니다.
      </p>
      <button
        type="submit"
        disabled={submitting}
        style={{
          width: 170,
          height: 42,
          padding: "0 12px",
          border: "none",
          background: "#1b1b1b",
          color: "#fff",
          fontSize: 13,
          fontWeight: 700,
          textAlign: "left",
          cursor: submitting ? "default" : "pointer",
          opacity: submitting ? 0.6 : 1,
        }}
      >
        {submitting ? "변경 중..." : "비밀번호 변경"}
      </button>
    </form>
  );
}
