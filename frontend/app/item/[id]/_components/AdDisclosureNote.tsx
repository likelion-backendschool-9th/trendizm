import styles from "@/app/item/[id]/_components/Recommendations.module.css";
import { isAdminMarked, paidDisclosures } from "@/app/item/_lib/adDisclosure";
import type { ItemAdDisclosure } from "@/app/item/_lib/types";
import Icon from "@/components/Icon";

// 추천 카드 아래에 광고 표시의 뜻을 풀어 쓴 한 줄. 우리 서비스가 확인한 것이 아니라 작성자가 밝힌 내용임을 알린다.
// 관리자가 광고로 표시했으면 그 사실을 알리고, 작성자가 밝힌 대가가 있으면 이어서 적는다.
// "해당 없음"은 아무것도 그리지 않는다. 대가를 먼저 보는 이유는 AdDisclosureTags.tsx와 같다.
export default function AdDisclosureNote({ values }: { values: ItemAdDisclosure[] }) {
  const paid = paidDisclosures(values);
  if (isAdminMarked(values)) {
    return (
      <p className={styles.adNote}>
        <Icon name="shield" size={14} />
        <span>
          운영자가 확인해 광고로 표시한 추천이에요.{" "}
          {paid.length > 0
            ? `작성자가 밝힌 내용: ${paid.map((option) => option.label).join(", ")}`
            : "작성자는 광고임을 밝히지 않았어요."}
        </span>
      </p>
    );
  }
  if (paid.length > 0) {
    return (
      <p className={styles.adNote}>
        <Icon name="alert" size={14} />
        <span>광고 표시: {paid.map((option) => option.label).join(", ")} · 작성자가 밝힌 내용이에요.</span>
      </p>
    );
  }
  if (values.includes("self-paid")) {
    return (
      <p className={styles.adNote}>
        <Icon name="user" size={14} />
        <span>작성자가 직접 구매한 제품이라고 밝혔어요.</span>
      </p>
    );
  }
  return null;
}
