import type { ItemAdDisclosure } from "@/app/item/_lib/types";

// 추천한 사람이 고른 광고 표시 태그(광고·협찬은 노랑, 내돈내산은 민트). "해당 없음"이면 아무것도 그리지 않는다.
// 쓰는 곳: 상세의 추천 아이템 카드(잠긴 카드 포함), 목록의 추천 아이템 캐러셀
export default function AdDisclosureTag({ value }: { value: ItemAdDisclosure }) {
  if (value === "ad") {
    return <span className="b-tag b-tag-y">광고·협찬</span>;
  }
  if (value === "self-paid") {
    return <span className="b-tag b-tag-m">내돈내산</span>;
  }
  return null;
}
