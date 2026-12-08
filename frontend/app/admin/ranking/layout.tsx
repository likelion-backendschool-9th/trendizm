import type { Metadata } from "next";

// 관리자 플랫폼별 트렌드 순위 화면(page.tsx)이 클라이언트 컴포넌트라 탭 제목을 여기서 정한다(#232).

export const metadata: Metadata = {
  title: "플랫폼별 트렌드 순위 · 관리자",
};

export default function AdminRankingLayout({ children }: LayoutProps<"/admin/ranking">) {
  return children;
}
