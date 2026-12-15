import type { Metadata } from "next";

// 로그인 화면(page.tsx)이 클라이언트 컴포넌트라 탭 제목을 여기서 정한다(#232).

export const metadata: Metadata = {
  title: "로그인",
};

export default function LoginLayout({ children }: LayoutProps<"/login">) {
  return children;
}
