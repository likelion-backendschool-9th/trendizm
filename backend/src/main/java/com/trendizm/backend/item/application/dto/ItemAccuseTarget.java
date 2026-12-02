package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신고 목록에 붙일 아이템 신고 대상 하나(질문 글·추천 아이템·댓글). 숨김·삭제된 대상도 준다.
 * - authorId: 대상 글을 쓴 회원 id
 * - title: 질문 글·추천 아이템의 제목. 댓글이면 null
 * - text: 질문 글 본문, 추천 아이템 설명, 댓글 내용
 * - status: 질문 글 public/hidden, 추천 아이템 public/ad_marked/hidden(숨겼으면 광고 표시와 상관없이 hidden), 댓글 public/deleted
 * - questionId, questionTitle: 대상이 속한 질문 글. 찾지 못하면 questionTitle이 null
 * - updatedAt: 댓글을 마지막으로 고친 시각. 신고보다 늦으면 신고 뒤에 내용이 바뀐 것이다. 작성자가 고칠 수 없는 질문 글·추천 아이템과
 *   삭제된 댓글(지울 때도 updated_at이 바뀐다)은 null
 */
public record ItemAccuseTarget(
        Long id,
        Long authorId,
        String title,
        String text,
        String status,
        Long questionId,
        String questionTitle,
        LocalDateTime updatedAt
) {
}
