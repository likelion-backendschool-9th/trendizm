"use client";

import { useRouter } from "next/navigation";
import { ITEM_QUESTION_SORTS, type ItemQuestionSort } from "@/app/item/_lib/types";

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

  return (
    // 정렬 상자 옆에 글자를 두지 않는다. 이름은 스크린 리더에만 알린다
    <select
      aria-label="정렬"
      className="b-select b-select-sm"
      value={sort}
      onChange={(event) => change(event.target.value as ItemQuestionSort)}
    >
      {ITEM_QUESTION_SORTS.map((option) => (
        <option key={option.slug} value={option.slug}>
          {option.name}
        </option>
      ))}
    </select>
  );
}
