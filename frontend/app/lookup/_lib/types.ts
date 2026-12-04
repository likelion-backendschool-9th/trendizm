// 밈 검색 API(/api/lookup) 응답 중 화면에서 쓰는 값.

import type { OpinionSort } from "@/lib/lookupLinks";

/** 밈 문서. 같은 단어라도 출처(sourceUrl)가 다르면 다른 문서다 */
export type Meme = {
  id: number;
  word: string;
  sourceUrl: string;
  title: string | null;
  /** 저장한 이미지 파일명. 주소는 thumbnailSrc로 만든다 */
  thumbnail: string | null;
  /** 관리자가 비윤리적인 단어로 경고했는지. true면 내용을 보이기 전에 확인을 받는다(WarningGate) */
  warned: boolean;
  createdAt: string;
};

/** 의견(뜻 한 줄 + 본문) */
export type MemeOpinion = {
  id: number;
  memeId: number;
  authorNickname: string;
  meaning: string;
  content: string;
  agreeCount: number;
  /** 보는 사람의 투표. 투표하지 않았거나 로그인하지 않았으면 null */
  myVote: MemeVote | null;
};

export type MemeVote = "agree" | "disagree";

/** 투표·취소 결과. 처리한 뒤의 값이다 */
export type MemeVoteResult = {
  agreeCount: number;
  myVote: MemeVote | null;
};

export const OPINION_SORTS: { slug: OpinionSort; label: string }[] = [
  { slug: "trust", label: "신뢰도순" },
  { slug: "latest", label: "최신순" },
];
