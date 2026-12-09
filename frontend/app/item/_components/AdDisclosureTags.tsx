import { isAdminMarked, paidDisclosures } from "@/app/item/_lib/adDisclosure";
import type { ItemAdDisclosure } from "@/app/item/_lib/types";
import Icon from "@/components/Icon";

type AdDisclosureTagsProps = {
  values: ItemAdDisclosure[];
  /** 좁은 자리(목록 캐러셀)에서는 "광고" 태그만 그리고 고른 항목은 뺀다 */
  compact?: boolean;
};

// 추천한 사람이 고른 광고 표시 태그. 대가를 받았으면 "광고"와 고른 항목을 노랑으로 그린다.
// "해당 없음"은 아무것도 그리지 않는다.
// 관리자가 광고로 표시했으면 "운영자 확인 광고"를 검정으로 그린다.
// 쓰는 곳: 상세의 추천 아이템 카드(잠긴 카드 포함), 목록의 추천 아이템 캐러셀
export default function AdDisclosureTags({ values, compact = false }: AdDisclosureTagsProps) {
  const paid = paidDisclosures(values);
  const adminMarked = isAdminMarked(values);
  if (paid.length === 0 && !adminMarked) {
    return null;
  }
  return (
    <>
      {(compact || paid.length > 0) && <span className="b-tag b-tag-y">광고</span>}
      {!compact &&
        paid.map((option) => (
          <span key={option.slug} className="b-tag b-tag-y">
            {option.label}
          </span>
        ))}
      {!compact && adminMarked && (
        <span className="b-tag b-tag-admin">
          <Icon name="shield" size={12} />
          운영자 확인 광고
        </span>
      )}
    </>
  );
}
