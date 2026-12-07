"use client";

// 마이페이지 > 개인정보 설정의 수신 및 동의 설정. 누르면 바로 저장한다.
// 서비스 알림을 끄면 새 알림(종 알림)이 만들어지지 않는다(백엔드 isNotificationEnabled)
import Link from "next/link";
import { useState } from "react";
import { ApiError } from "@/lib/api/types";
import { updateProfile, useMyProfile, type MemberProfile } from "@/app/mypage/_components/useMyProfile";
import styles from "@/app/mypage/privacy/page.module.css";
import Icon from "@/components/Icon";
import { POLICY_LINKS } from "@/lib/policyLinks";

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
    return <p className={`card text-danger ${styles.state}`}>수신 설정을 불러오지 못했습니다.</p>;
  }
  if (!profile) {
    return <p className={`card ${styles.state}`}>불러오는 중…</p>;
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
    <div className={`card ${styles.consent}`}>
      {error && (
        <p role="alert" className={`text-danger ${styles.state}`}>
          {error}
        </p>
      )}
      <ul className="list-divided">
        {SETTINGS.map((setting) => {
          const enabled = profile[setting.key];
          return (
            <li key={setting.key} className={styles.row}>
              <div className={styles.rowText}>
                <p className={styles.rowTitle}>{setting.title}</p>
                <p className={styles.rowDesc}>{setting.description}</p>
              </div>
              {/* 켜짐/꺼짐 스위치. 모양은 .switch가 aria-pressed를 보고 그린다 */}
              <button
                type="button"
                aria-pressed={enabled}
                aria-label={`${setting.title} ${enabled ? "끄기" : "켜기"}`}
                disabled={saving !== null}
                onClick={() => toggle(setting.key)}
                className={styles.switch}
              >
                {saving === setting.key ? "저장 중" : enabled ? "켜짐" : "꺼짐"}
              </button>
            </li>
          );
        })}
      </ul>
      <Link href={POLICY_LINKS.privacy.href} className={styles.policy}>
        개인정보 처리방침 보기
        <Icon name="arrow-right" size={14} strokeWidth={2} />
      </Link>
    </div>
  );
}
