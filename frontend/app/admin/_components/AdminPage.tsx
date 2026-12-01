import Link from "next/link";
import type { ReactNode } from "react";
import AdminMenu from "@/app/admin/_components/AdminMenu";
import styles from "@/app/admin/_components/AdminPage.module.css";
import Logo from "@/components/Logo";

type AdminPageProps = {
  title: string;
  description: string;
  // 경로 마지막 칸. 없으면 '홈 / 관리자'까지만 보인다.
  current?: string;
  children: ReactNode;
};

// 관리자 화면 공통 틀: 왼쪽 메뉴 단(로고, 관리자 메뉴), 오른쪽 본문(경로, 제목, 설명, 내용).
// /admin 아래에서는 공통 헤더·푸터가 숨으므로 이 틀이 화면 전체를 채운다.
// 767px 이하에서는 메뉴 단이 본문 위로 올라가 드롭다운 메뉴가 된다(AdminPage.module.css, AdminMenu.module.css).
export default function AdminPage({
  title,
  description,
  current,
  children,
}: AdminPageProps) {
  return (
    <div className={styles.shell}>
      <div className={styles.sidebar}>
        <div className={styles.sidebarInner}>
          <div className={styles.brand}>
            <Link href="/admin" className={styles.logo}>
              <Logo size={22} priority />
            </Link>
            <span className="badge">관리자</span>
          </div>
          <AdminMenu />
        </div>
      </div>

      <main className={styles.main}>
        <header className={styles.head}>
          <nav aria-label="경로" className="breadcrumb">
            <Link href="/">홈</Link>
            {current ? <Link href="/admin">관리자</Link> : <span aria-current="page">관리자</span>}
            {current && <span aria-current="page">{current}</span>}
          </nav>
          <h1 className={`page-title ${styles.title}`}>{title}</h1>
          <p className={`page-desc ${styles.desc}`}>{description}</p>
        </header>
        {children}
      </main>
    </div>
  );
}
