import Link from "next/link";
import styles from "@/app/item/_components/CategoryNav.module.css";
import { ITEM_CATEGORIES } from "@/app/item/_lib/categories";

type CategoryNavProps = {
  // 없으면 '전체'(/item)가 선택된 것으로 보여 준다.
  cate?: string;
  subcate?: string;
};

// 와이어프레임: 카테고리 상태 · 대분류별
// 대분류 탭 한 줄(.b-utabs)과 선택한 대분류의 소분류 칩 한 줄(.b-chip). 고른 것은 aria-current로 알린다.
export default function CategoryNav({ cate, subcate }: CategoryNavProps) {
  const current = ITEM_CATEGORIES.find((category) => category.slug === cate);
  const tabs = [
    { slug: "", name: "전체", href: "/item" },
    ...ITEM_CATEGORIES.map((category) => ({
      slug: category.slug,
      name: category.name,
      href: `/item/cate/${category.slug}`,
    })),
  ];
  const subcategories = current
    ? [
        { slug: "", name: "전체", href: `/item/cate/${current.slug}` },
        ...current.subcategories.map((subcategory) => ({
          ...subcategory,
          href: `/item/cate/${current.slug}/${subcategory.slug}`,
        })),
      ]
    : [];

  return (
    <nav aria-label="카테고리" className={styles.nav}>
      <ul className="b-utabs">
        {tabs.map((tab) => {
          const selected = (current?.slug ?? "") === tab.slug;

          return (
            <li key={tab.href}>
              <Link href={tab.href} aria-current={selected ? "page" : undefined}>
                {tab.name}
              </Link>
            </li>
          );
        })}
      </ul>

      {subcategories.length > 0 && (
        <ul aria-label="하위 카테고리" className="b-chips">
          {subcategories.map((subcategory) => {
            const selected = (subcate ?? "") === subcategory.slug;

            return (
              <li key={subcategory.href}>
                <Link href={subcategory.href} aria-current={selected ? "page" : undefined} className="b-chip">
                  {subcategory.name}
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </nav>
  );
}
