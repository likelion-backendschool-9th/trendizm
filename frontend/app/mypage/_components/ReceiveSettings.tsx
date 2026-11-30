"use client";

// 마이페이지 > 개인정보 설정의 수신 및 동의 설정. 누르면 바로 저장한다.
// 서비스 알림을 끄면 새 알림(종 알림)이 만들어지지 않는다(백엔드 isNotificationEnabled)
import { useState } from "react";
import { ApiError } from "@/lib/api/types";
import { updateProfile, useMyProfile, type MemberProfile } from "@/app/mypage/_components/useMyProfile";

type SettingKey = "notificationEnabled" | "marketingAgreed";

const SETTINGS: { key: SettingKey; title: string; description: string }[] = [
  { key: "notificationEnabled", title: "서비스 알림", description: "댓글·추천 등 서비스 이용 알림을 받습니다." },
  { key: "marketingAgreed", title: "마케팅 정보", description: "이벤트 및 혜택 정보를 받습니다." },
];

export default function ReceiveSettings() {
  const { profile, setProfile, failed } = useMyProfile();
  const [saving, setSaving] = useState<SettingKey | null>(null);
  const [error, setError] = useState<string>();

  if (failed) {
    return <p style={{ marginTop: 14, fontSize: 13, color: "#c62828" }}>수신 설정을 불러오지 못했습니다.</p>;
  }
  if (!profile) {
    return <p style={{ marginTop: 14, fontSize: 13, color: "#555" }}>불러오는 중…</p>;
  }

  async function toggle(key: SettingKey) {
    if (saving || !profile) {
      return;
    }
    setSaving(key);
    setError(undefined);
    try {
      const updated: MemberProfile = await updateProfile({ [key]: !profile[key] });
      setProfile(updated);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "설정을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    } finally {
      setSaving(null);
    }
  }

  return (
    <>
      {error && (
        <p role="alert" style={{ marginTop: 14, fontSize: 13, color: "#c62828" }}>
          {error}
        </p>
      )}
      <ul style={{ display: "flex", flexDirection: "column", gap: 12, marginTop: 14, listStyle: "none" }}>
        {SETTINGS.map((setting) => {
          const enabled = profile[setting.key];
          return (
            <li
              key={setting.key}
              style={{
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                padding: "6px 26px 8px 16px",
                border: "1px solid #999",
              }}
            >
              <div>
                <p style={{ fontSize: 14 }}>{setting.title}</p>
                <p style={{ marginTop: 4, fontSize: 11, color: "#555" }}>{setting.description}</p>
              </div>
              <button
                type="button"
                aria-pressed={enabled}
                aria-label={`${setting.title} ${enabled ? "끄기" : "켜기"}`}
                disabled={saving !== null}
                onClick={() => toggle(setting.key)}
                style={{
                  width: 86,
                  height: 28,
                  padding: "0 12px",
                  border: "1px solid #999",
                  background: enabled ? "#f2f2f2" : "#fff",
                  fontSize: 12,
                  textAlign: "left",
                  cursor: saving ? "default" : "pointer",
                }}
              >
                {saving === setting.key ? "저장 중" : enabled ? "켜짐" : "꺼짐"}
              </button>
            </li>
          );
        })}
      </ul>
    </>
  );
}
