/** 2026-11-24T10:15:30.123 → 2026.11.24 */
export const formatDate = (value: string) => value.slice(0, 10).replaceAll("-", ".");

/** 12345 → 12,345 */
export const formatCount = (value: number) => value.toLocaleString("ko-KR");

/** 2026-11-24T10:15:30.123 → 2026.11.24 10:15 */
export const formatDateTime = (value: string) => `${formatDate(value)} ${value.slice(11, 16)}`;
