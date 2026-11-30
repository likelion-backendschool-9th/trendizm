package com.trendizm.backend.accuse.application.dto;

/**
 * 신고 저장. target은 신고 대상 엔티티의 테이블 이름 상수(예: Meme.TABLE_NAME = "memes")를 넘긴다. 손으로 문자열을 쓰지 않는다.
 * reason은 사유 slug: "sexual", "hate", "ad", "false_info", "etc" (다른 도메인은 accuse의 enum을 import할 수 없다).
 * 대상이 실제로 있는지는 이 명령을 보내는 도메인이 먼저 확인하고, 그때 읽은 대상의 작성자 id를 targetUserId로 넘긴다.
 * targetUserId는 자기 글 신고 검사에 쓰고, 신고받은 회원으로 accuses.target_user_id에 저장한다(관리자가 회원별로 받은 신고를 볼 때 쓴다).
 * 작성자를 모르면(탈퇴 등) null을 넘긴다.
 */
public record CreateAccuseCommand(
        String target,
        Long targetId,
        Long targetUserId,
        Long userId,
        String reason,
        String description
) {
}
