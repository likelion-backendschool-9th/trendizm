package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 관리자 신고 목록에 붙일 아이템 신고 대상 하나(질문 글·추천 아이템·댓글). 숨김·삭제된 대상도 준다.
 * - authorId: 대상 글을 쓴 회원 id
 * - title: 질문 글·추천 아이템의 제목. 댓글이면 null
 * - text: 질문 글 본문, 추천 아이템 설명, 댓글 내용
 * - status: 질문 글 public/hidden, 추천 아이템 public/ad_marked/hidden(숨겼으면 광고 표시와 상관없이 hidden), 댓글 public/deleted
 * - questionId, questionTitle: 대상이 속한 질문 글. 찾지 못하면 questionTitle이 null
 * - questionHidden: 속한 질문 글이 숨김인지. 숨긴 질문 글은 사용자 화면에서 열 수 없다
 * - updatedAt: 댓글을 마지막으로 고친 시각. 신고보다 늦으면 신고 뒤에 내용이 바뀐 것이다. 작성자가 고칠 수 없는 질문 글·추천 아이템과
 *   삭제된 댓글(지울 때도 updated_at이 바뀐다)은 null
 * - recommendation: 추천 아이템에만 있는 내용. 질문 글·댓글이면 null
 */
public record ItemAccuseTargetResponse(
        Long id,
        Long authorId,
        String title,
        String text,
        String status,
        Long questionId,
        String questionTitle,
        boolean questionHidden,
        LocalDateTime updatedAt,
        Recommendation recommendation
) {

    /**
     * 관리자가 광고인지 판단할 때 보는 추천 아이템 내용. 회원에게는 잠겨 있는 값이라 관리자 API에서만 쓴다.
     * seller·linkUrl·imageUrl은 등록할 때 비웠으면 null이고, adDisclosures는 광고 표시 slug 목록이다
     * (ItemAdDisclosure, 관리자가 표시했으면 admin-marked 포함)
     */
    public record Recommendation(String seller, String linkUrl, String imageUrl, List<String> adDisclosures) {
    }
}
