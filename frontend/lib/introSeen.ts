// 서비스 소개(/intro)를 봤는지, 또는 홈의 안내 띠를 닫았는지(#247).
// 이 브라우저에만 기록하고 서버에는 저장하지 않는다. 다른 기기·브라우저에서는 다시 보인다.
// 저장소를 쓸 수 없는 환경(사파리 사생활 보호 등)에서는 기록하지 못해도 조용히 넘어간다.

const KEY = "trendizm:intro-seen";
const EVENT = "trendizm:intro-seen";

export function hasSeenIntro(): boolean {
  try {
    return window.localStorage.getItem(KEY) === "1";
  } catch {
    return false;
  }
}

export function markIntroSeen(): void {
  try {
    window.localStorage.setItem(KEY, "1");
  } catch {
    // 기록하지 못하면 다음 방문에 띠가 다시 보일 뿐이다
  }
  window.dispatchEvent(new Event(EVENT));
}

/** useSyncExternalStore에 넘기는 구독. 같은 탭에서 닫았을 때(EVENT)와 다른 탭에서 바뀌었을 때(storage) 다시 읽는다 */
export function subscribeIntroSeen(onChange: () => void): () => void {
  window.addEventListener(EVENT, onChange);
  window.addEventListener("storage", onChange);
  return () => {
    window.removeEventListener(EVENT, onChange);
    window.removeEventListener("storage", onChange);
  };
}
