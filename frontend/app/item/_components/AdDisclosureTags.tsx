import { AD_DISCLOSURES, type AdDisclosureOption } from "@/app/item/_lib/adDisclosure";
import type { ItemAdDisclosure } from "@/app/item/_lib/types";

type AdDisclosureTagsProps = {
  values: ItemAdDisclosure[];
  /** 좁은 자리(목록 캐러셀)에서는 대가를 받은 항목을 모두 "광고" 태그 하나로 줄인다 */
  compact?: boolean;
};

// 추천 아이템의 광고 표시 태그. 대가를 받은 항목은 노랑, 내돈내산은 민트, 운영자 확인 광고는 검정이고 "해당 없음"은 그리지 않는다.
// 운영자가 광고로 확인했으면 추천한 사람이 고른 내돈내산은 사실과 달라 그리지 않는다.
// 쓰는 곳: 상세의 추천 아이템 카드(잠긴 카드 포함), 목록의 추천 아이템 캐러셀
export default function AdDisclosureTags({ values, compact = false }: AdDisclosureTagsProps) {
  const adminMarked = values.includes("admin-marked");
  const options = AD_DISCLOSURES.filter(
    (option) => option.tag && values.includes(option.slug) && !(adminMarked && option.slug === "self-paid"),
  );
  if (compact && options.some((option) => !option.exclusive)) {
    return <span className="b-tag b-tag-y">광고</span>;
  }
  return options.map((option) => (
    <span key={option.slug} className={`b-tag ${tagColor(option)}`}>
      {option.tag}
    </span>
  ));
}

function tagColor(option: AdDisclosureOption) {
  if (option.adminOnly) {
    return "b-tag-admin";
  }
  return option.exclusive ? "b-tag-m" : "b-tag-y";
}
