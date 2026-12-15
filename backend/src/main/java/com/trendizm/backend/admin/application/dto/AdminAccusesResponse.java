package com.trendizm.backend.admin.application.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 관리자 신고 내역의 카드 하나(신고가 들어온 대상 하나).
 * - type: 대상 종류 slug (예: "meme-comments"), typeLabel: 화면 이름 (예: "밈 댓글")
 * - count: 처리 대기 보기면 대기 신고 수, 처리됨 보기면 처리된 신고 수
 * - reasonCounts: 사유 slug별 건수. 예: { "hate": 2, "etc": 1 }
 * - lastAt: 처리 대기 보기면 마지막 신고 시각, 처리됨 보기면 마지막 처리 시각
 * - closeAction: 처리됨 보기에서 마지막 처리 slug(dismissed, hidden, warned, deleted, ad_marked). 처리 대기 보기거나 모르면 null
 * - authorId, authorNickname: 대상 글 작성자. 탈퇴했거나 찾을 수 없으면 닉네임이 "탈퇴한 회원"
 * - title: 제목이 있는 대상(문서·질문 글·추천 아이템·후기)의 제목. 댓글·의견이면 null
 * - text: 본문(의견은 뜻과 설명, 댓글은 내용)
 * - status: 대상의 지금 상태. 문서 public/warned/hidden, 의견·질문 글 public/hidden, 댓글 public/deleted,
 *   추천 아이템 public/ad_marked/hidden(숨겼으면 광고 표시와 상관없이 hidden), 후기 public/hidden/content_hidden(속한 콘텐츠가 숨김)
 * - contextId, contextTitle, contextUrl: 대상이 속한 곳. 밈은 문서 id·단어·출처 URL, 아이템은 질문 글 id·제목, 후기는 콘텐츠 id·제목
 * - contextHidden: 아이템이 속한 질문 글이 숨김인지(사용자 화면에서 열 수 없다). 밈·후기는 false
 * - editedAfterAccuse: 후기·아이템 댓글이 신고된 뒤 고쳐졌는지. 처리 대기 보기는 대기 신고 중 첫 신고 시각, 처리됨 보기는 마지막 처리 시각보다
 *   늦게 고쳐졌으면 true. 다른 종류는 false
 * - warning: 평점 후기의 경고문(작성자가 본문을 가릴 때 씀). 가리지 않았거나 다른 종류면 null
 * - recommendation: 추천 아이템의 판매처·링크·이미지·광고 표시. 다른 종류면 null
 * 대상을 찾을 수 없으면(지워진 행 등) 신고 정보만 채우고 나머지는 null이다.
 */
public record AdminAccusesResponse(
        String type,
        String typeLabel,
        Long targetId,
        long count,
        Map<String, Long> reasonCounts,
        LocalDateTime lastAt,
        String closeAction,
        Long authorId,
        String authorNickname,
        String title,
        String text,
        String status,
        Long contextId,
        String contextTitle,
        String contextUrl,
        boolean contextHidden,
        boolean editedAfterAccuse,
        String warning,
        AdminAccuseRecommendationResponse recommendation
) {
}
