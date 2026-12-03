// 관리자 밈 등록 관리 API 응답. 백엔드 lookup.application.dto와 같은 모양이다.

/** GET /api/admin/memes 목록의 문서 하나 */
export type AdminMeme = {
  id: number;
  word: string;
  title: string | null;
  sourceUrl: string;
  /** 경고(warned) 문서도 사용자에게 보이는 문서다 */
  status: "public" | "warned" | "hidden";
  /** 공개 의견 수 */
  interpretationCount: number;
  createdAt: string;
};

/** GET /api/admin/memes/stats */
export type AdminMemeStats = {
  total: number;
  /** 공개 중. 경고 문서도 들어간다 */
  visible: number;
  hidden: number;
};
