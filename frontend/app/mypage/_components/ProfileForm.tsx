"use client";

// 마이페이지 > 개인정보 설정의 기본 정보(닉네임 변경). 이메일은 바꿀 수 없어 읽기 전용으로 보여 준다.
// 닉네임이 바뀌면 헤더도 새 닉네임을 보여 주도록 화면 전체를 다시 불러온다(헤더는 처음 그릴 때 한 번만 내 정보를 확인한다)
import { useState, useSyncExternalStore, type FormEvent } from "react";
import { ApiError } from "@/lib/api/types";
import { isValidNicknameFormat, NICKNAME_FORMAT_MESSAGE } from "@/lib/nickname";
import { updateProfile, useMyProfile } from "@/app/mypage/_components/useMyProfile";

const SAVED_QUERY = "saved=profile";

/** 닉네임 저장 후 다시 불러온 화면인지(주소의 ?saved=profile) */
function useSavedAfterReload(): boolean {
  return useSyncExternalStore(
    () => () => {},
    () => new URLSearchParams(window.location.search).get("saved") === "profile",
    () => false,
  );
}

/** 가입과 같은 규칙(백엔드 UpdateProfileRequest). 서버도 다시 확인한다 */
function validate(nickname: string): string | undefined {
  if (!nickname) {
    return "닉네임을 입력해 주세요.";
  }
  if (nickname.length < 2 || nickname.length > 30) {
    return "닉네임은 2자 이상 30자 이하여야 합니다.";
  }
  if (!isValidNicknameFormat(nickname)) {
    return NICKNAME_FORMAT_MESSAGE;
  }
  return undefined;
}

function toMessage(error: unknown): { nickname?: string; form?: string } {
  if (!(error instanceof ApiError)) {
    return { form: "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요." };
  }
  if (error.code === "DUPLICATE_NICKNAME") {
    return { nickname: error.message };
  }
  const nickname = error.fieldMessage("nickname");
  return nickname ? { nickname } : { form: error.message };
}

const inputStyle = {
  height: 42,
  padding: "0 14px",
  border: "1px solid #999",
  fontSize: 13,
} as const;

export default function ProfileForm() {
  const { profile, failed } = useMyProfile();
  const [errors, setErrors] = useState<{ nickname?: string; form?: string }>({});
  const [submitting, setSubmitting] = useState(false);
  const savedAfterReload = useSavedAfterReload();
  // null이면 아직 이 화면에서 저장을 누르지 않았다. 그때는 다시 불러온 화면인지로 저장 완료를 보여 준다
  const [saved, setSaved] = useState<boolean | null>(null);
  const showSaved = saved ?? savedAfterReload;

  if (failed) {
    return <p style={{ marginTop: 14, fontSize: 13, color: "#c62828" }}>내 정보를 불러오지 못했습니다.</p>;
  }
  if (!profile) {
    return <p style={{ marginTop: 14, fontSize: 13, color: "#555" }}>불러오는 중…</p>;
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting || !profile) {
      return;
    }
    setSaved(false);
    const nickname = String(new FormData(event.currentTarget).get("nickname") ?? "").trim();
    const error = validate(nickname);
    setErrors(error ? { nickname: error } : {});
    if (error) {
      return;
    }
    if (nickname === profile.nickname) {
      setSaved(true);
      return;
    }

    setSubmitting(true);
    try {
      await updateProfile({ nickname });
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.assign(`${window.location.pathname}?${SAVED_QUERY}`);
    } catch (caught) {
      setSubmitting(false);
      setErrors(toMessage(caught));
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
      <label style={{ display: "flex", flexDirection: "column", gap: 8, fontSize: 14 }}>
        닉네임
        <input
          type="text"
          name="nickname"
          defaultValue={profile.nickname}
          autoComplete="nickname"
          maxLength={30}
          aria-invalid={errors.nickname ? true : undefined}
          aria-describedby={errors.nickname ? "nickname-error" : undefined}
          style={{ ...inputStyle, border: `1px solid ${errors.nickname ? "#c62828" : "#999"}`, background: "#fff" }}
        />
        {errors.nickname && (
          <span id="nickname-error" style={{ fontSize: 12, fontWeight: 400, color: "#c62828" }}>
            {errors.nickname}
          </span>
        )}
      </label>
      <label style={{ display: "flex", flexDirection: "column", gap: 8, fontSize: 14 }}>
        이메일
        <input type="email" name="email" value={profile.email} readOnly style={{ ...inputStyle, background: "#f2f2f2" }} />
      </label>
      <p style={{ fontSize: 12, color: "#555" }}>
        닉네임은 2자 이상 30자 이하, 공백 없이 입력하세요. 이메일은 변경할 수 없습니다.
      </p>
      {showSaved && (
        <p role="status" style={{ fontSize: 13, color: "#2e7d32" }}>
          저장했습니다.
        </p>
      )}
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
        {submitting ? "저장 중…" : "변경사항 저장"}
      </button>
    </form>
  );
}
