// 최근 등록된 문서의 예시 데이터. 아직 API가 없어 화면 모양을 잡으려고 둔 것이다.
// 밈 검색 - 리스트(/lookup/recents)와 메인페이지의 "최근 등록된 문서"가 같이 쓴다. 배열 순서가 최근 등록순이다.
// TODO(lookup): 최근 등록 문서 API가 생기면 이 파일 대신 응답을 쓴다.

export type RecentDocument = {
  id: number;
  word: string;
  opinionCount: number;
  siteUrl: string;
  /** 가장 많이 동의한 의견 */
  topOpinion: { id: number; title: string; author: string; createdAt: string; agreeCount: number };
  /** 작성자가 남긴 인용 예문 */
  quotes: string[];
  comments: { id: number; author: string; createdAt: string; body: string }[];
};

export const RECENT_DOCUMENTS: RecentDocument[] = [
  {
    id: 1,
    word: "알잘딱깔센",
    opinionCount: 10,
    siteUrl: "video.example.com/watch/01",
    topOpinion: {
      id: 1,
      title: "의견 제목",
      author: "게시자",
      createdAt: "2026-01-01 14:00",
      agreeCount: 24,
    },
    quotes: ["“이 자료는 알잘딱깔센으로 정리해 줘.”", "“설명 안 해도 알잘딱깔센이네.”"],
    comments: [
      {
        id: 1,
        author: "사용자 01",
        createdAt: "2026-01-01 15:00",
        body: "사용 예시를 보니 어떤 상황에서 쓰는지 알겠어요.",
      },
      {
        id: 2,
        author: "사용자 02",
        createdAt: "2026-01-01 15:10",
        body: "영상에서는 일을 깔끔하게 끝내 달라는 의미 같네요.",
      },
    ],
  },
  {
    id: 2,
    word: "중꺾마",
    opinionCount: 7,
    siteUrl: "blog.example.com/meme/03",
    topOpinion: {
      id: 3,
      title: "의견 제목",
      author: "게시자",
      createdAt: "2026-01-02 10:00",
      agreeCount: 11,
    },
    quotes: ["“결과는 아쉽지만 중꺾마로 다시 도전하자.”", "“끝까지 해보는 거야. 중꺾마!”"],
    comments: [
      {
        id: 3,
        author: "사용자 05",
        createdAt: "2026-01-02 11:00",
        body: "결과보다 계속 도전하는 마음이 중요하다는 말이네요.",
      },
    ],
  },
  {
    id: 3,
    word: "폼 미쳤다",
    opinionCount: 3,
    siteUrl: "social.example.com/post/05",
    topOpinion: {
      id: 5,
      title: "의견 제목",
      author: "게시자",
      createdAt: "2026-01-03 09:30",
      agreeCount: 16,
    },
    quotes: ["“오늘 무대 폼 미쳤다.”", "“이번 시즌 폼 미쳤다 진짜.”"],
    comments: [
      {
        id: 4,
        author: "사용자 08",
        createdAt: "2026-01-03 10:00",
        body: "실력이나 상태가 아주 좋을 때 쓰는 말이군요.",
      },
    ],
  },
];
