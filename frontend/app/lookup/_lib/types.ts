// 밈 검색 API(/api/lookup) 응답 중 화면에서 쓰는 값.

import type { OpinionSort } from "@/lib/lookupLinks";

/** 밈 문서. 같은 단어라도 출처(sourceUrl)가 다르면 다른 문서다 */
export type Meme = {
  id: number;
  word: string;
  /** PC에서 열 출처 주소 */
  sourceUrl: string;
  /** 모바일에서 열 출처 주소. PC 주소와 같을 수 있다 */
  sourceMobileUrl: string;
  /** 출처 게시판 이름. 규칙이 없거나 못 구하면 null */
  sourceSubforumName: string | null;
  /** 출처 게시판 목록 주소. 이름과 같이 있거나 같이 null */
  sourceSubforumUrl: string | null;
  title: string | null;
  /** 저장한 이미지 파일명. 주소는 thumbnailSrc로 만든다 */
  thumbnail: string | null;
  /** 관리자가 비윤리적인 단어로 경고했는지. true면 내용을 보이기 전에 확인을 받는다(WarningGate) */
  warned: boolean;
  /** 보는 사람이 문서를 처음 만든 회원인지. 내 문서는 신고할 수 없다 */
  mine: boolean;
  /** 보는 사람이 이미 신고했는지 */
  accusedByMe: boolean;
  createdAt: string;
};

/** 의견(뜻 한 줄 + 본문 + 예문) */
export type MemeOpinion = {
  id: number;
  memeId: number;
  authorNickname: string;
  meaning: string;
  content: string;
  /** 사용 예문. 없으면 빈 배열 */
  examples: string[];
  agreeCount: number;
  createdAt: string;
  /** createdAt과 다르면 고친 의견이다 */
  updatedAt: string;
  /** 보는 사람의 투표. 투표하지 않았거나 로그인하지 않았으면 null */
  myVote: MemeVote | null;
  /** 대댓글은 세지 않는다 */
  commentCount: number;
  /** 보는 사람이 작성자인지 */
  mine: boolean;
  /** 보는 사람이 이미 신고했는지 */
  accusedByMe: boolean;
};

/** 댓글 하나. 대댓글이면 replies가 비어 있다 */
export type MemeComment = {
  id: number;
  /** 삭제된 댓글이면 null */
  authorNickname: string | null;
  content: string | null;
  likeCount: number;
  likedByMe: boolean;
  mine: boolean;
  accusedByMe: boolean;
  /** 지웠지만 대댓글이 남아 있는 댓글 */
  deleted: boolean;
  createdAt: string;
  updatedAt: string;
  replies: MemeComment[];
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
