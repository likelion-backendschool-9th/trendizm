// 관리자 밈 등록 관리 API 응답. 백엔드 admin.application.dto의 AdminMemesResponse·AdminMemesStatsResponse와 같은 모양이다.

/** GET /api/admin/memes 목록의 문서 하나 */
export type AdminMeme = {
  id: number;
  word: string;
  title: string | null;
  sourceUrl: string;
  /** 경고(warned) 문서도 사용자에게 보이는 문서다 */
  status: "public" | "warned" | "hidden";
  /** 저장한 썸네일 파일명. 주소는 thumbnailSrc로 만든다. 없으면 null */
  thumbnail: string | null;
  /** 공개 의견 수 */
  interpretationCount: number;
  createdAt: string;
  /** AI 판단 보조(#60 4번): AI가 부적절하다고 표시했고 아직 확인하지 않았을 때만 있다 */
  ai: AdminMemeAiFlag | null;
};

/** AI 표시. reason은 신고 사유 slug(sexual, hate, ad, false_info, etc), reasonLabel은 화면 이름 */
export type AdminMemeAiFlag = {
  reason: string;
  reasonLabel: string;
  explanation: string | null;
};

/** GET /api/admin/memes/{memeId}/interpretations 의 의견 하나. 숨긴 의견도 들어 있다 */
export type AdminMemeInterpretation = {
  id: number;
  meaning: string;
  content: string;
  /** 사용 예문. 없으면 빈 배열 */
  examples: string[];
  authorNickname: string;
  agreeCount: number;
  disagreeCount: number;
  status: "public" | "hidden";
  createdAt: string;
  /** 공개 의견 중 AI가 검토하는 신뢰도 상위 의견이면 true. 숨긴 의견은 false */
  aiReviewed: boolean;
};

/** GET /api/admin/memes/stats */
export type AdminMemeStats = {
  total: number;
  /** 공개 중. 경고 문서도 들어간다 */
  visible: number;
  hidden: number;
  /** AI가 표시했고 아직 확인하지 않은 문서 수("AI 확인 필요") */
  aiToCheck: number;
};

/** POST /api/admin/memes/{id}/thumbnail/refresh. found가 false면 meme.thumbnail은 예전 그대로다 */
export type AdminMemeThumbnailRefresh = {
  found: boolean;
  meme: AdminMeme;
};
