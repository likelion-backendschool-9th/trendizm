package com.trendizm.backend.admin.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 회원 관리의 회원 하나. 탈퇴한 회원은 나오지 않는다.
 * - admin: 관리자 계정인지. 관리자는 이용을 제한할 수 없다
 * - suspended: 이용 제한 중인지, sanctionId: 지금 걸려 있는 제재의 id(제한을 풀 때 쓴다). 제한 중이 아니면 null
 * - postCount: 쓴 글(밈 의견·질문 글·추천 아이템), commentCount: 쓴 댓글(밈·아이템, 대댓글 포함), reviewCount: 쓴 평점 후기.
 *   숨긴 글은 세고 삭제한 댓글은 세지 않는다
 */
public record AdminMembersResponse(
        Long id,
        String nickname,
        String email,
        boolean admin,
        boolean suspended,
        Long sanctionId,
        LocalDateTime createdAt,
        long postCount,
        long commentCount,
        long reviewCount
) {
}
