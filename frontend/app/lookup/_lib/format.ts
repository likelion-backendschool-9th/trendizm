/** 백엔드 시각(2026-11-24T10:15:30.123)을 2026-11-24 10:15로 */
export function formatDateTime(value: string): string {
  return value.slice(0, 16).replace("T", " ");
}
