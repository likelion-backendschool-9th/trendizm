"use client";

// 마이페이지 첫 화면의 프로필 요약(닉네임·이메일·가입일)
import { formatJoinedAt, useMyProfile } from "@/app/mypage/_components/useMyProfile";

export default function ProfileSummary() {
  const { profile, failed } = useMyProfile();

  if (failed) {
    return <p style={{ flex: 1, fontSize: 13, color: "#c62828" }}>내 정보를 불러오지 못했습니다.</p>;
  }
  return (
    <div style={{ flex: 1 }} aria-busy={profile ? undefined : true}>
      <h1 style={{ fontSize: 22, fontWeight: 700 }}>{profile?.nickname ?? "불러오는 중"}</h1>
      <p style={{ marginTop: 14, fontSize: 14, color: "#555" }}>{profile?.email ?? " "}</p>
      <p style={{ marginTop: 14, fontSize: 12, color: "#555" }}>
        가입일 {profile ? formatJoinedAt(profile.joinedAt) : ""}
      </p>
    </div>
  );
}
