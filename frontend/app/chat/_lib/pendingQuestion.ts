// 다른 화면(메인, 밈 검색)에서 쓴 질문을 챗봇 화면으로 넘긴다. 로그인 화면을 거쳐도 같은 탭이면 이어진다.
// 주소(?q=)로 넘기지 않는 까닭: 질문이 접속 로그에 남고, 남이 만든 링크를 누르기만 해도 질문이 보내져 하루 횟수가 줄어든다.

const KEY = "trendizm.chat.pending";
/** 로그인하다 그만둔 질문이 한참 뒤에 저절로 보내지지 않게 이 시간이 지나면 버린다 */
const MAX_AGE_MS = 10 * 60 * 1000;

/** 질문 최대 글자 수. 백엔드 AskQuestionRequest와 같다 */
export const MAX_QUESTION_LENGTH = 500;

export function savePendingQuestion(question: string) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ question, savedAt: Date.now() }));
  } catch {
    // 저장소를 막아 둔 브라우저에서는 질문을 이어 주지 못하고 빈 챗봇 화면이 열린다
  }
}

/** 넘겨받은 질문을 꺼내고 지운다. 없거나 오래됐으면 null */
export function takePendingQuestion(): string | null {
  try {
    const saved = sessionStorage.getItem(KEY);
    sessionStorage.removeItem(KEY);
    const pending = saved ? (JSON.parse(saved) as { question?: unknown; savedAt?: unknown }) : null;
    if (typeof pending?.question !== "string" || typeof pending.savedAt !== "number") {
      return null;
    }
    return Date.now() - pending.savedAt < MAX_AGE_MS ? pending.question : null;
  } catch {
    return null;
  }
}
