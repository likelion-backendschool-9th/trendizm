import type { Metadata } from "next";
import Link from "next/link";
import ActivitySummary from "@/app/mypage/_components/ActivitySummary";
import ProfileSummary from "@/app/mypage/_components/ProfileSummary";
import RecentMemes from "@/app/mypage/_components/RecentMemes";
import styles from "@/app/mypage/page.module.css";
import Icon from "@/components/Icon";

// 와이어프레임: 마이페이지. 프로필 요약(ProfileSummary)과 활동 요약의 보유 포인트·작성한 댓글 수(ActivitySummary, #189)가 연결됨.
// 와이어프레임의 "최근 활동" 자리에는 활동 기록으로 최근 본 밈을 보인다(#194). 저장한 콘텐츠는 기능이 정해지지 않아 "준비 중"(#13).

/** 첫 화면에 보이는 최근 본 밈 수. 더 보려면 "전체 보기"(/mypage/recent) */
const RECENT_SIZE = 3;

const SETTINGS = [
  {
    name: "개인정보 관리",
    value: "이메일 · 비밀번호",
    href: "/mypage/privacy",
  },
  { name: "알림 설정", value: "서비스 알림 관리", href: "/mypage/privacy" },
  { name: "사용자화 정보", value: "연령대 · 관심사 · 취미", href: "/mypage/further" },
  // TODO: 고객 지원 화면이 생기면 링크 연결
  { name: "고객 지원", value: "문의 및 도움말" },
];

export const metadata: Metadata = {
  title: "마이페이지",
};

export default function MypagePage() {
  return (
    <main>
      <section aria-label="프로필 요약" className={`card card-pad ${styles.profile}`}>
        <ProfileSummary />
        <Link href="/mypage/privacy" className={`btn btn-secondary ${styles.edit}`}>
          <Icon name="edit" size={16} />
          프로필 편집
        </Link>
      </section>

      <section aria-label="활동 요약" className={styles.summary}>
        <ActivitySummary />
      </section>

      <section className={styles.section}>
        <header className="section-head">
          <h2 className="section-title">최근 본 밈</h2>
          <Link href="/mypage/recent" className="section-more">
            전체 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
          </Link>
        </header>
        <RecentMemes size={RECENT_SIZE} />
      </section>

      <section className={styles.section}>
        <header className="section-head">
          <h2 className="section-title">저장한 콘텐츠</h2>
          {/* TODO: 저장 기능이 생기면 링크 연결(#13) */}
          <span className={`section-more ${styles.moreOff}`}>
            전체 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
          </span>
        </header>
        <p className={`card ${styles.preparing}`}>준비 중이에요. 저장 기능이 생기면 여기에서 보여 드릴게요.</p>
      </section>

      <section className={styles.section}>
        <header className="section-head">
          <h2 className="section-title">계정 설정</h2>
        </header>
        <ul className={`card list-divided ${styles.settings}`}>
          {SETTINGS.map((setting) => {
            const row = (
              <>
                <span className={styles.settingName}>{setting.name}</span>
                <span className={styles.settingValue}>{setting.value}</span>
                <Icon name="chevron-right" size={16} strokeWidth={2} className={styles.settingArrow} />
              </>
            );

            return (
              <li key={setting.name}>
                {setting.href ? (
                  <Link href={setting.href} className={styles.setting}>
                    {row}
                  </Link>
                ) : (
                  <div className={styles.setting}>{row}</div>
                )}
              </li>
            );
          })}
        </ul>
      </section>
    </main>
  );
}
