// 개인정보 설정 (mypage/privacy)
// 기본 정보(ProfileForm), 비밀번호 변경(PasswordChangeForm), 수신 설정(ReceiveSettings), 회원 탈퇴(WithdrawSection)
import PasswordChangeForm from "@/app/mypage/_components/PasswordChangeForm";
import ProfileForm from "@/app/mypage/_components/ProfileForm";
import ReceiveSettings from "@/app/mypage/_components/ReceiveSettings";
import WithdrawSection from "@/app/mypage/_components/WithdrawSection";

export default function PrivacyPage() {
  return (
    <main style={{ display: "flex", flexDirection: "column", gap: 24 }}>
      <header style={{ marginBottom: 12 }}>
        <h1 style={{ fontSize: 26, fontWeight: 700 }}>개인정보 설정</h1>
        <p style={{ marginTop: 14, fontSize: 13, color: "#555" }}>
          계정 정보를 확인하고 보안 설정을 변경할 수 있습니다.
        </p>
      </header>

      <section style={{ padding: "22px 22px 20px", border: "1px solid #999" }}>
        <h2 style={{ fontSize: 20, fontWeight: 700 }}>기본 정보</h2>
        <ProfileForm />
      </section>

      <section style={{ padding: "22px 22px 28px", border: "1px solid #999" }}>
        <h2 style={{ fontSize: 20, fontWeight: 700 }}>비밀번호 변경</h2>
        <PasswordChangeForm />
      </section>

      <section style={{ padding: "22px 22px 20px", border: "1px solid #999" }}>
        <h2 style={{ fontSize: 20, fontWeight: 700 }}>수신 및 동의 설정</h2>
        <ReceiveSettings />
        {/* TODO: 개인정보 처리방침 화면이 생기면 링크 연결 */}
        <p style={{ marginTop: 12, fontSize: 12, color: "#555" }}>
          개인정보 처리방침 보기 →
        </p>
      </section>

      <section style={{ padding: "22px 22px 12px", border: "1px solid #999" }}>
        <h2 style={{ fontSize: 20, fontWeight: 700 }}>계정 관리</h2>
        <WithdrawSection />
      </section>
    </main>
  );
}
