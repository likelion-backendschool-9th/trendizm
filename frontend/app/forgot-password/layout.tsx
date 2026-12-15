import type { Metadata } from "next";

// 비밀번호 찾기 화면(page.tsx)이 클라이언트 컴포넌트라 탭 제목을 여기서 정한다(#232). 새 비밀번호 화면(reset)은 자기 제목을 쓰고, 메일 발송 안내(sent)는 이 제목을 그대로 쓴다.

export const metadata: Metadata = {
  // 문자열로 두면 하위 화면(추가 정보 입력·새 비밀번호 설정 등)의 제목에 " | trendizm"이 붙지 않아서 template을 다시 정한다
  title: { default: "비밀번호 찾기", template: "%s | trendizm" },
};

export default function ForgotPasswordLayout({ children }: LayoutProps<"/forgot-password">) {
  return children;
}
