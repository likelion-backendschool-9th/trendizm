import type { ItemAdDisclosure } from "@/app/item/_lib/types";

type AdDisclosureOption = {
  slug: ItemAdDisclosure;
  /** 등록 폼과 카드에 보이는 이름 (백엔드 ItemAdDisclosure의 label과 같다) */
  label: string;
  /** 다른 항목과 함께 고를 수 없는지 */
  exclusive?: boolean;
};

/** 추천한 사람이 고르는 광고 표시. 폼에 보이는 순서다. 관리자가 붙이는 admin-marked는 폼에 나오면 안 되어 넣지 않는다 */
export const AD_DISCLOSURES: AdDisclosureOption[] = [
  { slug: "paid-ad", label: "유료 광고" },
  { slug: "free-product", label: "제품·서비스 무상 제공" },
  { slug: "discount", label: "할인·쿠폰 제공" },
  { slug: "affiliate", label: "제휴링크(수수료)" },
  { slug: "insider", label: "직원·관계자" },
  { slug: "self-paid", label: "직접 구매", exclusive: true },
  { slug: "none", label: "해당 없음", exclusive: true },
];

/** 고른 것 중 대가를 받은 항목(유료 광고, 무상 제공 등). 직접 구매와 해당 없음은 빠진다 */
export function paidDisclosures(values: ItemAdDisclosure[]): AdDisclosureOption[] {
  return AD_DISCLOSURES.filter((option) => !option.exclusive && values.includes(option.slug));
}

/** 관리자가 광고로 확인해 표시했는지 */
export function isAdminMarked(values: ItemAdDisclosure[]): boolean {
  return values.includes("admin-marked");
}

/** 태그나 안내 문장으로 보여 줄 광고 표시가 있는지. "해당 없음"이거나 화면이 모르는 값뿐이면 false */
export function hasAdLabel(values: ItemAdDisclosure[]): boolean {
  return isAdminMarked(values) || values.includes("self-paid") || paidDisclosures(values).length > 0;
}

/** 누른 항목을 켜거나 끈 결과. 하나만 고르는 항목을 켜면 나머지를 풀고, 다른 항목을 켜면 하나만 고르는 항목을 푼다 */
export function toggleAdDisclosure(selected: ItemAdDisclosure[], slug: ItemAdDisclosure): ItemAdDisclosure[] {
  if (selected.includes(slug)) {
    return selected.filter((value) => value !== slug);
  }
  const isExclusive = (value: ItemAdDisclosure) =>
    AD_DISCLOSURES.some((option) => option.slug === value && option.exclusive);
  return isExclusive(slug) ? [slug] : [...selected.filter((value) => !isExclusive(value)), slug];
}
