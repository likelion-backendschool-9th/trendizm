"use client";

// 마이페이지에서 쓰는 내 정보(백엔드 GET /api/members/me). BFF catch-all 프록시를 거친다.
// 로그인이 풀렸으면 apiFetch가 로그인 화면으로 보낸다.
import { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api/client";

export type MemberProfile = {
  email: string;
  nickname: string;
  /** 가입 시각(서버 LocalDateTime, 예: 2026-11-30T10:20:30) */
  joinedAt: string;
  /** 서비스 알림(종 알림) 수신 */
  notificationEnabled: boolean;
  marketingAgreed: boolean;
};

export type UpdateProfileBody = Partial<Pick<MemberProfile, "nickname" | "notificationEnabled" | "marketingAgreed">>;

export const PROFILE_PATH = "/api/members/me";

export function updateProfile(body: UpdateProfileBody) {
  return apiFetch<MemberProfile>(PROFILE_PATH, { method: "PATCH", body });
}

/** 2026-11-30T10:20:30 → 2026.11.30 */
export function formatJoinedAt(joinedAt: string) {
  return joinedAt.slice(0, 10).replaceAll("-", ".");
}

export function useMyProfile() {
  const [profile, setProfile] = useState<MemberProfile | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<MemberProfile>(PROFILE_PATH)
      .then((data) => {
        if (active) {
          setProfile(data);
        }
      })
      .catch(() => {
        if (active) {
          setFailed(true);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  return { profile, setProfile, failed };
}
