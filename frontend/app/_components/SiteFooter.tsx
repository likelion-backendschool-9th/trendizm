"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import styles from "@/app/_components/SiteFooter.module.css";
import { isStandalonePath, SITE_MENU } from "@/app/_components/siteMenu";
import Logo from "@/components/Logo";

// 와이어프레임: 공통 · 푸터 (footer)
// 관리자 화면인지 알아야 해서 클라이언트 컴포넌트로 둔다.
// 데스크톱은 로고와 2단 링크, 모바일은 로고·소개·묶음 이름을 세로로 쌓는다(같은 마크업을 CSS로 바꾼다).
// TODO: 운영 주체·연락처는 확정 후 기입한다. 결제를 실연동으로 바꿀 때 PG 심사에서 하단에 상호·대표자·사업자등록번호·연락처를
//  요구하는 경우가 많으니 그때 이 푸터 아래쪽(.bottom)에 넣는다.

const TAGLINE = "트렌드의 맥락을 발견하는 공간";

// 아직 화면이 없는 링크는 href 없이 글자와 "준비 중" 배지만 보인다(사이드바와 같은 표시, #276).
// 정책 화면(이용약관·개인정보 처리방침·운영정책) 링크는 팀 확인 전까지 내린다(#253). 화면 자체는 남아 있다.
const COLUMNS: { title: string; links: { label: string; href?: string }[] }[] = [
  {
    title: "서비스",
    links: SITE_MENU.map((item) => ({
      label: item.label,
      href: item.href,
    })),
  },
  {
    title: "안내",
    // TODO: 공지사항, 문의하기 화면이 생기면 연결
    links: [{ label: "서비스 소개", href: "/intro" }, { label: "공지사항" }, { label: "문의하기" }],
  },
];

export default function SiteFooter() {
  const pathname = usePathname();

  if (isStandalonePath(pathname)) {
    return null;
  }

  return (
    <>
      <footer className={styles.footer}>
        <div className={`container ${styles.inner}`}>
          <div className={styles.top}>
            <div className={styles.brand}>
              {/* 헤더 로고처럼 누르면 메인페이지로 간다 */}
              <Link href="/" className={styles.home}>
                <Logo size={24} />
              </Link>
              <p className={styles.tagline}>{TAGLINE}</p>
            </div>
            {COLUMNS.map((column) => (
              <section key={column.title} className={styles.column}>
                <h2 className={styles.columnTitle}>{column.title}</h2>
                <ul className={styles.links}>
                  {column.links.map((link) => (
                    <li key={link.label}>
                      {link.href ? (
                        <Link href={link.href}>{link.label}</Link>
                      ) : (
                        <span aria-disabled="true">
                          {link.label}
                          <span className={`badge ${styles.soon}`}>준비 중</span>
                        </span>
                      )}
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
          <div className={styles.bottom}>
            <p>© trendizm</p>
          </div>
        </div>
      </footer>

      {/* 모바일에서만 하단 고정 내비 높이만큼 비운다. */}
      <div aria-hidden className={styles.bottomNavSpace} />
    </>
  );
}
