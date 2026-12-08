// 서비스 소개(/intro)를 봤는지, 또는 홈의 안내 띠를 닫았는지(#247).
// 이 브라우저에만 기록하고 서버에는 저장하지 않는다. 다른 기기·브라우저에서는 다시 보인다.
// 저장소를 쓸 수 없는 환경(사이트 데이터 차단, 저장 공간 부족 등)에서도 이번 방문 동안은 닫힌 채로 두도록
// 이 페이지의 메모리(dismissed)에도 기록한다. 그때는 새로고침하거나 다시 오면 띠가 다시 보인다.

const KEY = "trendizm:intro-seen";
const EVENT = "trendizm:intro-seen";

/** 이번 방문(이 페이지가 열려 있는 동안)에 닫았거나 소개를 봤는지. 저장소가 실패해도 이 값으로 닫힌다 */
let dismissed = false;

export function hasSeenIntro(): boolean {
  if (dismissed) {
    return true;
  }
  try {
    return window.localStorage.getItem(KEY) === "1";
  } catch {
    return false;
  }
}

export function markIntroSeen(): void {
  dismissed = true;
  try {
    window.localStorage.setItem(KEY, "1");
  } catch {
    // 기록하지 못해도 이번 방문 동안은 dismissed로 닫혀 있고, 다음 방문에 다시 보일 뿐이다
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
