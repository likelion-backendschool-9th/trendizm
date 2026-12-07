"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FocusEvent, type FormEvent, type KeyboardEvent } from "react";
import styles from "@/app/signup/page.module.css";
import BModal from "@/components/BModal";
import PolicyBody from "@/components/PolicyBody";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type LoginMember } from "@/lib/api/types";
import { isValidNicknameFormat, NICKNAME_FORMAT_MESSAGE } from "@/lib/nickname";
import { MARKETING_CONSENT, PRIVACY_POLICY, TERMS as TERMS_OF_SERVICE, type PolicyDocument } from "@/lib/policies";

// 와이어프레임: 회원가입. 가운데 좁은 폼이다(styles/components-b.css의 b-authw·b-authbox).
// 오류는 해당 입력칸 아래에, 입력칸과 관계없는 오류는 폼 위에 표시한다.
// 이메일·닉네임은 칸을 벗어날 때 이미 쓰이는지 확인하고, 쓸 수 있으면 칸 아래에 민트색으로 알린다.
// 이메일 인증: [인증번호 받기] → 메일로 받은 6자리 입력 → [확인]. 인증을 마친 이메일만 가입할 수 있다(백엔드도 다시 확인한다).
// 인증한 뒤 이메일을 고치면 인증을 다시 해야 한다.
// 약관마다 "보기"를 누르면 그 자리에서 팝업으로 내용을 보인다(#213, lib/policies.ts). 입력한 값은 그대로 남고, 팝업의 [동의]로 체크할 수 있다.
// 가입하면 바로 로그인 상태가 되고 추가 정보 입력(/signup/further)으로 간다.

type FieldName = "email" | "nickname" | "password" | "passwordConfirm";
type TermName = "agreeTerms" | "agreePrivacy" | "agreeMarketing";
type Errors = Partial<Record<FieldName | TermName | "form", string>>;
type Values = Record<FieldName, string>;

const FIELDS: { name: FieldName; type: string; label: string; placeholder: string; autoComplete: string }[] = [
  {
    name: "email",
    type: "email",
    label: "이메일",
    placeholder: "이메일 주소를 입력하세요",
    autoComplete: "email",
  },
  {
    name: "nickname",
    type: "text",
    label: "닉네임",
    placeholder: "닉네임을 입력하세요",
    autoComplete: "nickname",
  },
  {
    name: "password",
    type: "password",
    label: "비밀번호",
    placeholder: "8자 이상 입력하세요",
    autoComplete: "new-password",
  },
  {
    name: "passwordConfirm",
    type: "password",
    label: "비밀번호 확인",
    placeholder: "비밀번호를 다시 입력하세요",
    autoComplete: "new-password",
  },
];

const TERMS: { name: TermName; label: string; required: boolean; document: PolicyDocument }[] = [
  { name: "agreeTerms", label: "[필수] 이용약관 동의", required: true, document: TERMS_OF_SERVICE },
  {
    name: "agreePrivacy",
    label: "[필수] 개인정보 처리방침 동의",
    required: true,
    document: PRIVACY_POLICY,
  },
  {
    name: "agreeMarketing",
    label: "[선택] 마케팅 정보 수신 동의",
    required: false,
    document: MARKETING_CONSENT,
  },
];

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 백엔드 EmailVerificationServiceImpl과 같은 값: 번호 유효 10분, 다시 받기 1분 */
const CODE_TTL_MS = 10 * 60 * 1000;
const RESEND_COOLDOWN_MS = 60 * 1000;

/** 이메일 인증 진행 상태. email은 백엔드와 같은 표준 형태(앞뒤 공백 제거 + 소문자) */
type Verification =
  | { step: "idle" }
  | { step: "sent"; email: string; expiresAt: number; resendAt: number }
  | { step: "verified"; email: string; token: string };

function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

/** 남은 시간(밀리초)을 "9:05"처럼 보여 준다 */
function formatRemaining(ms: number): string {
  const seconds = Math.max(0, Math.ceil(ms / 1000));
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

/** 중복 확인을 하는 입력칸과, 쓸 수 있을 때 칸 아래에 보일 문구 */
type CheckedName = "email" | "nickname";
const AVAILABLE_MESSAGE: Record<CheckedName, string> = {
  email: "사용할 수 있는 이메일이에요.",
  nickname: "사용할 수 있는 닉네임이에요.",
};

/** 가입 응답의 중복 오류 코드 → 표시할 입력칸. 백엔드는 이 오류에 필드 정보(errors)를 주지 않는다 */
const DUPLICATE_FIELD: Record<string, FieldName> = {
  DUPLICATE_EMAIL: "email",
  DUPLICATE_NICKNAME: "nickname",
};

/** 입력칸 하나를 검사한다. 규칙과 메시지는 백엔드 SignupRequest와 같게 둔다. 문제없으면 undefined */
function validateField(name: FieldName, values: Values): string | undefined {
  const value = values[name];
  switch (name) {
    case "email":
      if (!value) return "이메일을 입력해 주세요.";
      if (!EMAIL_PATTERN.test(value)) return "이메일 형식이 아닙니다.";
      if (value.length > 100) return "이메일은 100자 이하여야 합니다.";
      return undefined;
    case "nickname":
      if (!value) return "닉네임을 입력해 주세요.";
      if (!isValidNicknameFormat(value)) return NICKNAME_FORMAT_MESSAGE;
      if (value.length < 2 || value.length > 30) return "닉네임은 2자 이상 30자 이하여야 합니다.";
      return undefined;
    case "password":
      if (!value) return "비밀번호를 입력해 주세요.";
      if (value.length < 8 || value.length > 64) return "비밀번호는 8자 이상 64자 이하여야 합니다.";
      // 서버 BCrypt 한도(UTF-8 72바이트). 한글은 한 글자가 3바이트
      if (new TextEncoder().encode(value).length > 72)
        return "비밀번호가 너무 깁니다. 한글은 한 글자가 3바이트라 24자까지 쓸 수 있습니다(최대 72바이트).";
      return undefined;
    case "passwordConfirm":
      if (!value) return "비밀번호를 한 번 더 입력해 주세요.";
      if (value !== values.password) return "비밀번호가 일치하지 않습니다.";
      return undefined;
  }
}

function readValues(form: HTMLFormElement): Values {
  const data = new FormData(form);
  const read = (name: FieldName) => String(data.get(name) ?? "");
  return {
    email: read("email").trim(),
    nickname: read("nickname"),
    password: read("password"),
    passwordConfirm: read("passwordConfirm"),
  };
}

export default function SignupPage() {
  const [errors, setErrors] = useState<Errors>({});
  /** 중복 확인에서 쓸 수 있다고 나온 칸. 그 칸을 고치기 시작하면 지운다 */
  const [available, setAvailable] = useState<Partial<Record<CheckedName, boolean>>>({});
  const [agreed, setAgreed] = useState<Record<TermName, boolean>>({
    agreeTerms: false,
    agreePrivacy: false,
    agreeMarketing: false,
  });
  const [submitting, setSubmitting] = useState(false);
  /** "보기"로 내용을 보고 있는 약관 */
  const [viewing, setViewing] = useState<TermName | null>(null);
  const viewingTerm = TERMS.find((term) => term.name === viewing);
  const formRef = useRef<HTMLFormElement>(null);
  const [verification, setVerification] = useState<Verification>({ step: "idle" });
  const [code, setCode] = useState("");
  const [codeError, setCodeError] = useState<string>();
  const [sending, setSending] = useState(false);
  const [confirming, setConfirming] = useState(false);
  /** 남은 시간 표시용 현재 시각. 번호를 보낸 뒤에만 1초마다 바꾼다 */
  const [now, setNow] = useState(0);

  useEffect(() => {
    if (verification.step !== "sent") {
      return;
    }
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [verification.step]);

  const allAgreed = TERMS.every((term) => agreed[term.name]);

  function setFieldError(name: keyof Errors, message: string | undefined) {
    setErrors((prev) => ({ ...prev, [name]: message }));
  }

  /** 입력칸을 벗어나면 그 칸을 검사하고, 이메일·닉네임은 이미 쓰이는지 확인한다 */
  async function handleBlur(event: FocusEvent<HTMLInputElement>) {
    const name = event.target.name as FieldName;
    const values = readValues(event.target.form!);
    // 아직 아무것도 입력하지 않은 칸은 지나가기만 해도 오류를 띄우지 않는다
    if (!values[name]) {
      return;
    }
    const message = validateField(name, values);
    setFieldError(name, message);
    if (name === "password" && values.passwordConfirm) {
      setFieldError("passwordConfirm", validateField("passwordConfirm", values));
    }
    if (message || (name !== "email" && name !== "nickname")) {
      return;
    }

    const input = event.target;
    const query = `${name}=${encodeURIComponent(values[name])}`;
    try {
      const { available } = await apiFetch<{ available: boolean }>(`/api/auth/check-${name}?${query}`);
      if (!available) {
        setFieldError(
          name,
          name === "email" ? "이미 가입했거나 탈퇴 후 30일이 지나지 않은 이메일입니다." : "이미 사용 중인 닉네임입니다.",
        );
      } else if (input.form && readValues(input.form)[name] === values[name]) {
        // 확인하는 사이에 값을 고쳤으면 알리지 않는다(고친 값은 아직 확인하지 않았다)
        setAvailable((prev) => ({ ...prev, [name]: true }));
      }
    } catch (error) {
      // 중복 확인을 못 해도 가입할 때 서버가 다시 확인하므로 넘어간다. 형식 오류만 보여 준다
      if (error instanceof ApiError) {
        const fieldMessage = error.fieldMessage(name);
        if (fieldMessage) {
          setFieldError(name, fieldMessage);
        }
      }
    }
  }

  /** 인증번호를 메일로 보낸다. 다시 받을 때도 같은 함수다 */
  async function sendCode() {
    const form = formRef.current;
    if (!form || sending) {
      return;
    }
    const values = readValues(form);
    const message = validateField("email", values);
    if (message) {
      setFieldError("email", message);
      return;
    }
    setSending(true);
    setCodeError(undefined);
    try {
      await apiFetch("/api/auth/email-verification", { method: "POST", body: { email: values.email } });
      const sentAt = Date.now();
      setNow(sentAt);
      setCode("");
      setFieldError("email", undefined);
      setVerification({
        step: "sent",
        email: normalizeEmail(values.email),
        expiresAt: sentAt + CODE_TTL_MS,
        resendAt: sentAt + RESEND_COOLDOWN_MS,
      });
    } catch (error) {
      setFieldError(
        "email",
        error instanceof ApiError
          ? (error.fieldMessage("email") ?? error.message)
          : "인증번호를 보내지 못했습니다. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setSending(false);
    }
  }

  async function confirmCode() {
    if (verification.step !== "sent" || confirming) {
      return;
    }
    if (!/^\d{6}$/.test(code)) {
      setCodeError("인증번호는 숫자 6자리입니다.");
      return;
    }
    setConfirming(true);
    try {
      const { verificationToken } = await apiFetch<{ verificationToken: string }>(
        "/api/auth/email-verification/confirm",
        { method: "POST", body: { email: verification.email, code } },
      );
      setVerification({ step: "verified", email: verification.email, token: verificationToken });
      setCodeError(undefined);
      setFieldError("email", undefined);
    } catch (error) {
      setCodeError(
        error instanceof ApiError
          ? (error.fieldMessage("code") ?? error.message)
          : "인증번호를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setConfirming(false);
    }
  }

  /** 인증번호 칸에서 Enter를 누르면 가입 대신 번호 확인을 한다 */
  function handleCodeKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Enter") {
      event.preventDefault();
      void confirmCode();
    }
  }

  function toggleAll(checked: boolean) {
    setAgreed({ agreeTerms: checked, agreePrivacy: checked, agreeMarketing: checked });
    if (checked) {
      setErrors((prev) => ({ ...prev, agreeTerms: undefined, agreePrivacy: undefined }));
    }
  }

  function toggleTerm(name: TermName, checked: boolean) {
    setAgreed((prev) => ({ ...prev, [name]: checked }));
    if (checked) {
      setFieldError(name, undefined);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const values = readValues(event.currentTarget);

    const found: Errors = {};
    for (const field of FIELDS) {
      found[field.name] = validateField(field.name, values);
    }
    if (!found.email && (verification.step !== "verified" || verification.email !== normalizeEmail(values.email))) {
      found.email = "이메일 인증을 해 주세요.";
    }
    if (!agreed.agreeTerms) found.agreeTerms = "이용약관에 동의해 주세요.";
    if (!agreed.agreePrivacy) found.agreePrivacy = "개인정보 처리방침에 동의해 주세요.";
    setErrors(found);
    if (Object.values(found).some(Boolean)) {
      return;
    }

    setSubmitting(true);
    try {
      await apiFetch<LoginMember>("/api/auth/signup", {
        method: "POST",
        body: {
          email: values.email,
          password: values.password,
          nickname: values.nickname,
          agreeTerms: agreed.agreeTerms,
          agreePrivacy: agreed.agreePrivacy,
          marketingAgreed: agreed.agreeMarketing,
          // 이메일 인증을 마친 사람만 받는 토큰. 다른 사람의 인증으로 가입하지 못하게 한다
          emailVerificationToken: verification.step === "verified" ? verification.token : undefined,
        },
      });
      // 가입하면 바로 로그인 상태다. 헤더도 로그인 상태로 다시 그려지도록 전체 이동한다
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.assign("/signup/further");
    } catch (error) {
      setSubmitting(false);
      if (!(error instanceof ApiError)) {
        setErrors({ form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." });
        return;
      }
      if (error.code === "EMAIL_NOT_VERIFIED") {
        // 인증한 지 30분이 지났다. 처음부터 다시 인증한다
        setVerification({ step: "idle" });
        setErrors({ email: error.message });
        return;
      }
      const duplicateField = DUPLICATE_FIELD[error.code];
      if (duplicateField) {
        setErrors({ [duplicateField]: error.message });
        return;
      }
      if (error.errors.length > 0) {
        const fromServer: Errors = {};
        for (const fieldError of error.errors) {
          // 백엔드는 마케팅 동의를 marketingAgreed로 받는다
          const name = fieldError.field === "marketingAgreed" ? "agreeMarketing" : fieldError.field;
          fromServer[name as keyof Errors] = fieldError.message;
        }
        setErrors(fromServer);
        return;
      }
      setErrors({ form: error.message });
    }
  }

  /** 입력칸을 고치기 시작하면 그 칸의 오류와 "쓸 수 있어요" 안내를 지운다. 칸을 벗어날 때 다시 검사한다 */
  function clearError(name: FieldName) {
    if (errors[name]) {
      setFieldError(name, undefined);
    }
    if ((name === "email" || name === "nickname") && available[name]) {
      setAvailable((prev) => ({ ...prev, [name]: false }));
    }
    // 이메일을 고치면 앞에서 받은 번호·마친 인증은 다른 주소의 것이다
    if (name === "email" && verification.step !== "idle") {
      setVerification({ step: "idle" });
      setCode("");
      setCodeError(undefined);
    }
  }

  const verified = verification.step === "verified";
  const resendWait = verification.step === "sent" ? verification.resendAt - now : 0;
  const codeRemaining = verification.step === "sent" ? verification.expiresAt - now : 0;
  let sendLabel = "인증번호 받기";
  if (sending) sendLabel = "보내는 중…";
  else if (verified) sendLabel = "인증 완료";
  else if (verification.step === "sent")
    sendLabel = resendWait > 0 ? `다시 받기 (${Math.ceil(resendWait / 1000)}초)` : "다시 받기";

  return (
    <main className="b-page b-page-auth">
      <div className="b-authw">
        <div className="b-auth-head">
          <nav aria-label="경로" className="b-crumb">
            <Link href="/">홈</Link>
            <span aria-hidden="true">›</span>
            <span aria-current="page">회원가입</span>
          </nav>
          <h1>회원가입</h1>
          <p className="b-sub">계정을 만들고 관심 있는 트렌드를 저장해 보세요.</p>
        </div>

        {/* 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄우려고 noValidate를 쓴다 */}
        <form ref={formRef} noValidate onSubmit={handleSubmit} className="b-authbox">
          {errors.form && (
            <p role="alert" className="b-note b-note-err">
              {errors.form}
            </p>
          )}
          {FIELDS.map((field) => {
            const error = errors[field.name];
            const inputId = `signup-${field.name}`;
            const errorId = `${field.name}-error`;
            const availableMessage =
              field.name === "email" && verified
                ? "이메일 인증을 마쳤어요."
                : (field.name === "email" || field.name === "nickname") && available[field.name]
                  ? AVAILABLE_MESSAGE[field.name]
                  : undefined;
            const input = (
              <input
                id={inputId}
                type={field.type}
                name={field.name}
                placeholder={field.placeholder}
                autoComplete={field.autoComplete}
                required
                // 보내거나 확인하는 동안 이메일을 바꾸면 화면과 서버가 서로 다른 이메일을 보게 된다
                readOnly={field.name === "email" && (sending || confirming)}
                onBlur={handleBlur}
                onChange={() => clearError(field.name)}
                aria-invalid={error ? true : undefined}
                aria-describedby={error ? errorId : undefined}
                className="b-input"
              />
            );
            return (
              <div key={field.name} className="b-field">
                <label htmlFor={inputId} className="b-lab">
                  {field.label}
                </label>
                {field.name === "email" ? (
                  <div className={styles.inline}>
                    {input}
                    <button
                      type="button"
                      onClick={() => void sendCode()}
                      disabled={sending || verified || resendWait > 0}
                      className="b-btn b-btn-sec"
                    >
                      {sendLabel}
                    </button>
                  </div>
                ) : (
                  input
                )}
                {error ? (
                  <span id={errorId} className="b-err">
                    {error}
                  </span>
                ) : (
                  availableMessage && (
                    <span role="status" className={`b-hint ${styles.available}`}>
                      {availableMessage}
                    </span>
                  )
                )}
                {field.name === "passwordConfirm" && (
                  <span className="b-hint">* 비밀번호는 8자 이상으로 설정해 주세요.</span>
                )}
                {field.name === "email" && verification.step === "sent" && (
                  <div className={styles.code}>
                    <label htmlFor="signup-code" className="b-lab">
                      인증번호
                    </label>
                    <div className={styles.inline}>
                      <input
                        id="signup-code"
                        name="code"
                        inputMode="numeric"
                        autoComplete="one-time-code"
                        placeholder="메일로 받은 6자리"
                        value={code}
                        onChange={(event) => {
                          // maxLength를 쓰면 " 123456"처럼 공백이 섞인 채 붙여 넣을 때 숫자가 잘린다. 숫자만 남긴 뒤 6자리로 자른다
                          setCode(event.target.value.replace(/\D/g, "").slice(0, 6));
                          setCodeError(undefined);
                        }}
                        onKeyDown={handleCodeKeyDown}
                        aria-invalid={codeError ? true : undefined}
                        aria-describedby="code-help"
                        className="b-input"
                      />
                      <button
                        type="button"
                        onClick={() => void confirmCode()}
                        disabled={confirming || code.length !== 6}
                        className="b-btn b-btn-sec"
                      >
                        {confirming ? "확인 중…" : "확인"}
                      </button>
                    </div>
                    {codeError ? (
                      <span id="code-help" className="b-err">
                        {codeError}
                      </span>
                    ) : (
                      <span id="code-help" className="b-hint">
                        {codeRemaining > 0
                          ? `${formatRemaining(codeRemaining)} 안에 입력해 주세요. 메일이 안 보이면 스팸함도 확인해 주세요.`
                          : "인증번호가 만료됐어요. 다시 받아 주세요."}
                      </span>
                    )}
                  </div>
                )}
              </div>
            );
          })}

          <div className={styles.terms}>
            <label className="b-check">
              <input
                type="checkbox"
                name="agreeAll"
                checked={allAgreed}
                onChange={(event) => toggleAll(event.target.checked)}
              />
              <b className={styles.agreeAll}>전체 약관에 동의합니다</b>
            </label>
            {TERMS.map((term) => {
              const error = errors[term.name];
              return (
                <div key={term.name} className={styles.term}>
                  <div className="b-toolbar">
                    <label className="b-check">
                      <input
                        type="checkbox"
                        name={term.name}
                        required={term.required}
                        checked={agreed[term.name]}
                        onChange={(event) => toggleTerm(term.name, event.target.checked)}
                        aria-invalid={error ? true : undefined}
                        aria-describedby={error ? `${term.name}-error` : undefined}
                      />
                      {term.label}
                    </label>
                    <button
                      type="button"
                      className="b-mut b-fs-meta"
                      aria-haspopup="dialog"
                      aria-label={`${term.document.title} 내용 보기`}
                      onClick={() => setViewing(term.name)}
                    >
                      보기
                    </button>
                  </div>
                  {error && (
                    <p id={`${term.name}-error`} className="b-err">
                      {error}
                    </p>
                  )}
                </div>
              );
            })}
          </div>

          <button type="submit" disabled={submitting} className="b-btn b-btn-pri b-btn-lg b-btn-block">
            {submitting ? "가입 중…" : "가입하기"}
          </button>
        </form>

        <p className="b-auth-alt">
          이미 계정이 있나요? <Link href="/login">로그인</Link>
        </p>

        <BModal
          open={viewingTerm !== undefined}
          onClose={() => setViewing(null)}
          title={viewingTerm?.document.title ?? ""}
          wide
          actions={
            <>
              <button type="button" className="b-btn b-btn-sec" onClick={() => setViewing(null)}>
                닫기
              </button>
              <button
                type="button"
                className="b-btn b-btn-pri"
                onClick={() => {
                  if (viewingTerm) {
                    toggleTerm(viewingTerm.name, true);
                  }
                  setViewing(null);
                }}
              >
                동의
              </button>
            </>
          }
        >
          {viewingTerm && (
            <div
              className={styles.termBody}
              tabIndex={0}
              role="region"
              aria-label={`${viewingTerm.document.title} 내용`}
            >
              <PolicyBody document={viewingTerm.document} variant="b" headingLevel={3} />
            </div>
          )}
        </BModal>
      </div>
    </main>
  );
}
