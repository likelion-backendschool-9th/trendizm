// AI 검색 화면의 예시 데이터. 화면 모양을 잡으려고 둔 것이고, API가 생기면 지운다.
// TODO(lookup): AI 질문 생성·후보 검색 API가 생기면 이 파일 대신 응답을 쓴다.

/** AI가 단어를 좁히려고 묻는 질문 하나. 답은 알약 중 하나를 고른다 */
export type AiQuestion = {
  id: string;
  title: string;
  options: string[];
};

/** 단어가 쓰였을 가능성이 높은 사이트 주소 하나와, 그 주소에 등록된 단어들 */
export type AiCandidate = {
  id: number;
  /** 화면에 보일 사이트 이름. 예: YouTube */
  siteName: string;
  siteUrl: string;
  contentTitle: string;
  /** 답변과 얼마나 맞는지(0~100) */
  match: number;
  /** 이 후보를 고른 까닭 한 줄 */
  reason: string;
  words: AiCandidateWord[];
};

export type AiCandidateWord = {
  word: string;
  /** 가장 많이 동의한 의견의 뜻 */
  meaning: string;
  opinionCount: number;
};

export const AI_QUESTIONS: AiQuestion[] = [
  {
    id: "where",
    title: "이 단어를 어디에서 보셨나요?",
    options: ["YouTube", "Instagram", "X", "Threads", "TikTok", "커뮤니티·카페", "메신저·단톡방", "기억나지 않아요"],
  },
  {
    id: "mood",
    title: "어떤 분위기로 쓰였나요?",
    options: ["칭찬·응원", "놀림·비꼼", "감탄·리액션", "스스로 하는 다짐", "잘 모르겠어요"],
  },
  {
    id: "when",
    title: "언제쯤 보셨나요?",
    options: ["이번 주", "한 달 안", "몇 달 전", "1년도 더 전", "잘 모르겠어요"],
  },
];

/** 검색창 아래에 보이는 많이 찾는 밈 */
export const POPULAR_WORDS = ["중꺾마", "알잘딱깔센", "오히려 좋아", "폼 미쳤다", "억까"];

/** 입력한 단어를 넣어 후보 3개를 만든다. 입력한 단어가 예시 단어와 같으면 한 번만 보인다 */
export function sampleCandidates(word: string): AiCandidate[] {
  return buildCandidates(word).map((candidate) => ({
    ...candidate,
    words: candidate.words.filter((entry, index) => index === 0 || entry.word !== word),
  }));
}

function buildCandidates(word: string): AiCandidate[] {
  return [
    {
      id: 1,
      siteName: "YouTube",
      siteUrl: "video.example.com/watch/01",
      contentTitle: "경기 직후 인터뷰 모음",
      match: 92,
      reason: "고른 플랫폼과 분위기가 모두 맞아요",
      words: [
        { word, meaning: "포기하지 않는 마음을 강조한 표현", opinionCount: 7 },
        { word: "폼 미쳤다", meaning: "실력이나 상태가 정말 좋다는 뜻", opinionCount: 3 },
      ],
    },
    {
      id: 2,
      siteName: "커뮤니티",
      siteUrl: "community.example.com/post/02",
      contentTitle: "요즘 유행어 정리해 봄",
      match: 78,
      reason: "같은 시기에 이 단어가 가장 많이 언급됐어요",
      words: [
        { word, meaning: "결과보다 계속 도전하는 태도를 말함", opinionCount: 4 },
        { word: "오히려 좋아", meaning: "예상과 달라도 긍정적으로 받아들임", opinionCount: 6 },
        { word: "억까", meaning: "억지로 단점을 잡아 비판한다는 뜻", opinionCount: 5 },
      ],
    },
    {
      id: 3,
      siteName: "블로그",
      siteUrl: "blog.example.com/meme/03",
      contentTitle: "신조어 사전: 올해의 말",
      match: 61,
      reason: "단어 풀이가 자세하지만 분위기는 조금 달라요",
      words: [{ word, meaning: "끝까지 해 보자는 응원의 말", opinionCount: 2 }],
    },
  ];
}
