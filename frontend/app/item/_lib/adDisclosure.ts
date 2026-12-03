import type { ItemAdDisclosure } from "@/app/item/_lib/types";

export type AdDisclosureOption = {
  slug: ItemAdDisclosure;
  /** 등록 폼에 보이는 이름 (백엔드 ItemAdDisclosure의 label과 같다) */
  label: string;
  /** 카드 태그에 쓰는 짧은 이름. 없으면 태그를 그리지 않는다 */
  tag?: string;
  /** 다른 항목과 함께 고를 수 없는지 */
  exclusive?: boolean;
  /** 관리자가 붙이는 표시인지. 등록 폼에는 보이지 않는다 */
  adminOnly?: boolean;
};

/** 추천 아이템 광고 표시. 폼과 태그에 보이는 순서다 */
export const AD_DISCLOSURES: AdDisclosureOption[] = [
  { slug: "paid-ad", label: "유료 광고", tag: "유료 광고" },
  { slug: "free-product", label: "제품·서비스 무상 제공", tag: "무상 제공" },
  { slug: "discount", label: "할인·쿠폰 제공", tag: "할인·쿠폰" },
  { slug: "affiliate", label: "제휴 링크(수수료)", tag: "제휴 링크" },
  { slug: "insider", label: "직원·관계자", tag: "직원·관계자" },
  { slug: "self-paid", label: "내돈내산", tag: "내돈내산", exclusive: true },
  { slug: "none", label: "해당 없음", exclusive: true },
  { slug: "admin-marked", label: "운영자 확인 광고", tag: "운영자 확인 광고", adminOnly: true },
];

/** 추천한 사람이 등록 폼에서 고를 수 있는 광고 표시 */
export const SELECTABLE_AD_DISCLOSURES = AD_DISCLOSURES.filter((option) => !option.adminOnly);

/** 누른 항목을 켜거나 끈 결과. 하나만 고르는 항목을 켜면 나머지를 풀고, 다른 항목을 켜면 하나만 고르는 항목을 푼다 */
export function toggleAdDisclosure(selected: ItemAdDisclosure[], slug: ItemAdDisclosure): ItemAdDisclosure[] {
  if (selected.includes(slug)) {
    return selected.filter((value) => value !== slug);
  }
  const isExclusive = (value: ItemAdDisclosure) =>
    AD_DISCLOSURES.some((option) => option.slug === value && option.exclusive);
  return isExclusive(slug) ? [slug] : [...selected.filter((value) => !isExclusive(value)), slug];
}
