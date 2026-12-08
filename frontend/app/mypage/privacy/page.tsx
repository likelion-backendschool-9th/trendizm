import type { Metadata } from "next";
// 개인정보 설정 (mypage/privacy)
// 기본 정보(ProfileForm), 비밀번호 변경(PasswordChangeForm), 수신 설정(ReceiveSettings), 계정 관리(사용자화 정보·회원 탈퇴 화면으로 가는 링크)
// 구역마다 제목을 두고, 내용 상자(카드)는 각 컴포넌트가 그린다. 상자의 배치는 page.module.css에 있다.
import Link from "next/link";
import PasswordChangeForm from "@/app/mypage/_components/PasswordChangeForm";
import ProfileForm from "@/app/mypage/_components/ProfileForm";
import ReceiveSettings from "@/app/mypage/_components/ReceiveSettings";
import styles from "@/app/mypage/privacy/page.module.css";
import Icon from "@/components/Icon";

export const metadata: Metadata = {
  title: "개인정보 설정",
};

export default function PrivacyPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">개인정보 설정</h1>
          <p className="page-desc">계정 정보를 확인하고 보안 설정을 변경할 수 있습니다.</p>
        </div>
      </header>

      <section className="section">
        <header className="section-head">
          <h2 className="section-title">기본 정보</h2>
        </header>
        <ProfileForm />
      </section>

      <section className="section">
        <header className="section-head">
          <h2 className="section-title">비밀번호 변경</h2>
        </header>
        <PasswordChangeForm />
      </section>

      <section className="section">
        <header className="section-head">
          <h2 className="section-title">수신 및 동의 설정</h2>
        </header>
        <ReceiveSettings />
      </section>

      <section className="section">
        <header className="section-head">
          <h2 className="section-title">계정 관리</h2>
        </header>
        {/* 줄 사이 선은 수신 설정과 같은 list-divided가 긋는다 */}
        <div className="card list-divided">
          {/* 사용자화 정보는 메뉴·경로에서 이 화면 아래에 있어서, 여기서도 그 화면(/mypage/further)으로 갈 수 있게 한다 */}
          <div className={styles.row}>
            <p className={styles.rowDesc}>추천에 쓰는 연령대·관심사·취미</p>
            <Link href="/mypage/further" className="btn btn-secondary">
              사용자화 정보
              <Icon name="arrow-right" size={16} />
            </Link>
          </div>
          {/* 탈퇴는 이 화면에서 처리하지 않고 따로 둔 화면(/mypage/withdrawal)에서 한다 */}
          <div className={styles.row}>
            <p className={styles.rowDesc}>계정 및 데이터 삭제</p>
            <Link href="/mypage/withdrawal" className="btn btn-danger">
              회원 탈퇴
              <Icon name="arrow-right" size={16} />
            </Link>
          </div>
        </div>
      </section>
    </main>
  );
}
