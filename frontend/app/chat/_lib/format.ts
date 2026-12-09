const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;

/** 한국 시간으로 다음 자정까지 남은 시간(ms) */
export function msUntilKoreanMidnight(): number {
  return DAY_MS - ((Date.now() + KST_OFFSET_MS) % DAY_MS);
}
