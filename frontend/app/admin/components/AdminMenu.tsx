"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import styles from "@/app/admin/components/AdminMenu.module.css";
import Icon, { type IconName } from "@/components/Icon";

// 와이어프레임: 관리자 공통 메뉴 (wireframe). 신고 내역은 와이어프레임에 없고 이슈 #100으로 더했다.
const MENU: { label: string; href: string; icon: IconName }[] = [
  { label: "대시보드", href: "/admin", icon: "dashboard" },
  { label: "신고 내역", href: "/admin/accuses", icon: "flag" },
  { label: "밈 등록 관리", href: "/admin/memes", icon: "search" },
  { label: "회원 관리", href: "/admin/members", icon: "users" },
  { label: "포인트 관리", href: "/admin/points", icon: "point" },
  { label: "트렌드 아이템", href: "/admin/items", icon: "item" },
  { label: "호불호 평점 콘텐츠", href: "/admin/ratings", icon: "rating" },
  { label: "피드 리스트", href: "/admin/feeds", icon: "feed" },
  { label: "플랫폼 트렌드", href: "/admin/ranking", icon: "trend" },
];

// 하위 경로(예: /admin/memes/1)에서도 해당 메뉴를 선택된 것으로 본다.
// 대시보드(/admin)는 모든 관리자 화면의 상위 경로라서 정확히 그 주소일 때만 선택된 것으로 본다.
function isSelected(pathname: string, href: string) {
  if (href === "/admin") {
    return pathname === href;
  }
  return pathname === href || pathname.startsWith(`${href}/`);
}

// 현재 주소로 선택된 메뉴를 정해야 해서 클라이언트 컴포넌트로 둔다.
// 넓은 화면에서는 세로 목록, 767px 이하에서는 드롭다운(select) 하나로 보인다. 둘 다 그리고 CSS로 하나를 숨긴다.
export default function AdminMenu() {
  const pathname = usePathname();
  const router = useRouter();
  const current = MENU.find((item) => isSelected(pathname, item.href)) ?? MENU[0];

  return (
    <nav aria-label="관리자 메뉴">
      <h2 className={styles.title}>관리자 메뉴</h2>
      <ul className={styles.list}>
        {MENU.map((item) => {
          const selected = item === current;

          return (
            <li key={item.href}>
              <Link
                href={item.href}
                aria-current={selected ? "page" : undefined}
                className={styles.link}
              >
                <Icon name={item.icon} size={18} strokeWidth={selected ? 2 : 1.75} />
                {item.label}
              </Link>
            </li>
          );
        })}
      </ul>

      {/* 모바일: 고르면 바로 그 화면으로 간다. 아이콘은 지금 보는 메뉴의 것을 보인다 */}
      <div className={styles.dropdown}>
        <Icon name={current.icon} size={18} strokeWidth={2} className={styles.dropdownIcon} />
        <select
          aria-label="관리자 메뉴 이동"
          value={current.href}
          onChange={(event) => router.push(event.target.value)}
          className={`select ${styles.select}`}
        >
          {MENU.map((item) => (
            <option key={item.href} value={item.href}>
              {item.label}
            </option>
          ))}
        </select>
        <Icon name="chevron-down" size={14} strokeWidth={2} className={styles.dropdownArrow} />
      </div>
    </nav>
  );
}
