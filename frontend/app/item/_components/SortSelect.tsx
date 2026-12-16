"use client";

import { useRouter } from "next/navigation";
import styles from "@/app/item/_components/ItemList.module.css";
import { ITEM_QUESTION_SORTS, type ItemQuestionSort } from "@/app/item/_lib/types";
import Icon from "@/components/Icon";

type SortSelectProps = {
  /** 지금 목록 주소. 예: /item/cate/fashion */
  basePath: string;
  sort: ItemQuestionSort;
};

// 질문 글 목록 정렬 선택. 바꾸면 첫 페이지부터 다시 보여 준다(카테고리는 주소에 남아 유지된다).
export default function SortSelect({ basePath, sort }: SortSelectProps) {
  const router = useRouter();

  function change(next: ItemQuestionSort) {
    const query = new URLSearchParams();
    if (next !== "latest") {
      query.set("sort", next);
    }
    const search = query.toString();
    router.push(search ? `${basePath}?${search}` : basePath);
  }

  const current = ITEM_QUESTION_SORTS.find((option) => option.slug === sort) ?? ITEM_QUESTION_SORTS[0];

  return (
    // 보이는 것은 예전 정렬 글자(아이콘 + 이름 + 아래 화살표)이고, 그 위에 투명한 select를 겹쳐 누르면 목록이 열린다.
    // 키보드 초점은 select가 받고, 테두리는 감싼 칸(:has(:focus-visible))에 그린다. 이름은 스크린 리더에만 알린다
    <span className={styles.sort}>
      <Icon name="sort" size={16} />
      {current.name}
      <Icon name="chevron-down" size={14} />
      <select
        aria-label="정렬"
        className={styles.sortSelect}
        value={sort}
        onChange={(event) => change(event.target.value as ItemQuestionSort)}
      >
        {ITEM_QUESTION_SORTS.map((option) => (
          <option key={option.slug} value={option.slug}>
            {option.name}
          </option>
        ))}
      </select>
    </span>
  );
}
