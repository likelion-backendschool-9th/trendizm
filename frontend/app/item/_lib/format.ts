// 트렌드 아이템 화면에서 쓰는 표시 형식.

/** 백엔드 시각(예: 2026-11-24T10:15:30.123456)을 2026.11.24로 */
export function formatDate(value: string): string {
  const [date] = value.split("T");
  return date.replaceAll("-", ".");
}

/** 10000 → 10,000원 */
export function formatPrice(value: number): string {
  return `${value.toLocaleString("ko-KR")}원`;
}

/** 질문자가 해결 표시를 했으면 해결됨, 아니면 추천이 하나라도 있으면 추천 수, 없으면 답변 대기중 */
export function answerLabel(recommendationCount: number, solved = false): string {
  if (solved) {
    return "해결됨";
  }
  return recommendationCount > 0 ? `추천 ${recommendationCount}개` : "답변 대기중";
}

/** 상태 태그 색. 해결됨은 민트, 답변 대기중은 보라, 추천만 있으면 색 없이 둔다 */
export function answerTagClass(recommendationCount: number, solved = false): string {
  if (solved) {
    return "b-tag b-tag-m";
  }
  return recommendationCount > 0 ? "b-tag" : "b-tag b-tag-p";
}
