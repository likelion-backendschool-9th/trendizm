import Link from "next/link";
import styles from "@/app/item/_components/CategoryNav.module.css";
import { ITEM_CATEGORIES } from "@/app/item/_lib/categories";

type CategoryNavProps = {
  // 없으면 '전체'(/item)가 선택된 것으로 보여 준다.
  cate?: string;
  subcate?: string;
  /** 최신순이 아니면 카테고리를 바꿔도 ?sort=를 유지한다. 페이지는 첫 페이지로 돌아간다 */
  sort?: string;
};

// 와이어프레임: 카테고리 상태 · 대분류별
// 대분류 탭 한 줄(.b-utabs)과 선택한 대분류의 소분류 칩 한 줄(.b-chip). 고른 것은 aria-current로 알린다.
function withSort(href: string, sort?: string) {
  if (!sort || sort === "latest") {
    return href;
  }
  return `${href}?sort=${sort}`;
}

export default function CategoryNav({ cate, subcate, sort }: CategoryNavProps) {
  const current = ITEM_CATEGORIES.find((category) => category.slug === cate);
  const tabs = [
    { slug: "", name: "전체", href: withSort("/item", sort) },
    ...ITEM_CATEGORIES.map((category) => ({
      slug: category.slug,
      name: category.name,
      href: withSort(`/item/cate/${category.slug}`, sort),
    })),
  ];
  const subcategories = current
    ? [
        { slug: "", name: "전체", href: withSort(`/item/cate/${current.slug}`, sort) },
        ...current.subcategories.map((subcategory) => ({
          ...subcategory,
          href: withSort(`/item/cate/${current.slug}/${subcategory.slug}`, sort),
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
