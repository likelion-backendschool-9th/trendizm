import type { Metadata } from "next";
import LoginCheck from "@/app/login-check/_components/LoginCheck";
import styles from "@/app/_components/auth.module.css";

export const metadata: Metadata = {
  title: "로그인 확인",
};

// 로그인 상태를 확인하지 못했을 때 보이는 화면 (login-check?next=원래주소, #346).
// 로그인이 필요한 화면에 들어왔는데 토큰 재발급이 5xx나 네트워크 오류로 실패하면 /api/auth/session이 여기로 보낸다.
// 로그인이 풀린 것이 아닐 수 있어서 로그인 화면으로 보내지 않고, 이 화면이 다시 확인해 원래 화면으로 보낸다.
// 로그인 여부를 모르는 화면이라 헤더의 계정 버튼(SiteHeader.tsx)과 사이드바(siteMenu.ts의 isAuthPath)를 보이지 않는다.
export default function LoginCheckPage() {
  return (
    <main className={styles.page}>
      <LoginCheck />
    </main>
  );
}
