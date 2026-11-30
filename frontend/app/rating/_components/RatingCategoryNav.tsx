import Link from "next/link";
import styles from "@/app/rating/_components/RatingCategoryNav.module.css";
import { RATING_CATEGORIES } from "@/app/rating/_lib/categories";
import Icon from "@/components/Icon";

type RatingCategoryNavProps = {
  // 없으면 '전체'(/rating)가 선택된 것으로 보여 준다.
  cate?: string;
  subcate?: string;
};

// 와이어프레임: 컨텐츠 별 호/불호 평점 (rating) - 수정본의 카테고리 선택
// 아이콘 대분류 한 줄과 선택한 대분류의 소분류 한 줄.
// 평점 화면의 다른 부분은 b- 클래스·--b-* 토큰을 쓰지만, 이 카테고리 선택만 기본 토큰(--color-* 등)과 공용 .chip을 쓴다.
// 대분류는 같은 크기의 아이콘 칸(아이콘은 공용 Icon), 소분류는 알약(.chip)이다.
// 대분류 칸은 넓은 화면에서 한 줄(7칸), 좁은 화면에서는 바둑판으로 놓인다: 767px 이하 4칸×2줄, 479px 이하 '전체' 한 줄 + 3칸×2줄.
// 소분류 알약은 좁은 화면에서 좌우로 민다.
export default function RatingCategoryNav({ cate, subcate }: RatingCategoryNavProps) {
  const current = RATING_CATEGORIES.find((category) => category.slug === cate);
  const subcategories = current
    ? [
        { slug: "", name: "전체", href: `/rating/cate/${current.slug}` },
        ...current.subcategories.map((subcategory) => ({
          ...subcategory,
          href: `/rating/cate/${current.slug}/${subcategory.slug}`,
        })),
      ]
    : [];

  return (
    <nav aria-label="카테고리">
      <ul className={styles.tiles}>
        <li className={styles.all}>
          <Link href="/rating" aria-current={!current ? "page" : undefined} className={styles.tile}>
            <Icon name="grid" size={24} />
            전체
          </Link>
        </li>
        {RATING_CATEGORIES.map((category) => {
          const selected = category === current;

          return (
            <li key={category.slug}>
              <Link
                href={`/rating/cate/${category.slug}`}
                aria-current={selected ? "page" : undefined}
                className={styles.tile}
              >
                <Icon name={category.icon} size={24} />
                {category.name}
              </Link>
            </li>
          );
        })}
      </ul>

      {current && (
        <div className={styles.sub}>
          <p className={styles.subLabel}>{current.name}</p>
          <ul aria-label="하위 카테고리" className={`chip-scroll ${styles.chips}`}>
            {subcategories.map((subcategory) => {
              const selected = (subcate ?? "") === subcategory.slug;

              return (
                <li key={subcategory.href}>
                  <Link
                    href={subcategory.href}
                    aria-current={selected ? "page" : undefined}
                    className="chip"
                  >
                    {subcategory.name}
                  </Link>
                </li>
              );
            })}
          </ul>
        </div>
      )}
    </nav>
  );
}
