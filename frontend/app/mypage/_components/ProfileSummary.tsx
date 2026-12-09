"use client";

// 마이페이지 첫 화면의 프로필 요약(프로필 사진, 닉네임·이메일·가입일)
import styles from "@/app/mypage/_components/ProfileSummary.module.css";
import { formatJoinedAt, useMyProfile } from "@/app/mypage/_components/useMyProfile";

export default function ProfileSummary() {
  const { profile, failed } = useMyProfile();

  if (failed) {
    return <p className={`text-danger ${styles.failed}`}>내 정보를 불러오지 못했습니다.</p>;
  }
  return (
    <>
      {/* 프로필 사진이 없어 닉네임 첫 글자를 보인다. */}
      <span aria-hidden className={`avatar avatar-xl ${styles.avatar}`}>
        {profile?.nickname.slice(0, 1)}
      </span>
      <div className={styles.text} aria-busy={profile ? undefined : true}>
        <h1 className={styles.name}>{profile?.nickname ?? "불러오는 중"}</h1>
        <p className={styles.email}>{profile?.email}</p>
        <p className={`num ${styles.joined}`}>가입일 {profile ? formatJoinedAt(profile.joinedAt) : ""}</p>
      </div>
    </>
  );
}
