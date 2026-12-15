package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminMemberAccusesResponse;
import com.trendizm.backend.admin.application.dto.AdminReceivedAccuseResponse;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 회원 상세의 받은 신고 (#173) */
@SpringBootTest
@Transactional
class AdminReceivedAccuseTest {

    @Autowired private AdminMemberService adminMemberService;
    @Autowired private AccuseService accuseService;
    @Autowired private MemberService memberService;

    private Long writer;
    private Long reporter;
    private Long opinion;
    private Long comment;
    private Long review;

    /** writer가 받은 신고: 의견(대기, 긴 당시 글), 댓글(숨김 처리), 평점 후기(기각) */
    @BeforeEach
    void setUp() {
        writer = register("writer");
        reporter = register("reporter");
        opinion = accuse("meme_interpretations", 1L, "hate", "가".repeat(199) + "😀끝");
        comment = accuse("meme_comments", 2L, "ad", "짧은 댓글");
        accuseService.closeOpenAccuses("meme_comments", 2L, "hidden");
        review = accuse("ratings", 3L, "sexual", null);
        accuseService.closeOpenAccuses("ratings", 3L, "dismissed");
    }

    private Long register(String id) {
        return memberService.register(new RegisterMemberCommand(id + "@test.com", "encoded", id + "닉", false));
    }

    private Long accuse(String target, Long targetId, String reason, String content) {
        return accuseService.accuseLookupMeme(
                new CreateAccuseCommand(target, targetId, writer, reporter, reason, null, content))
                .id();
    }

    @Test
    @DisplayName("요약과 목록: 대상 종류는 신고 내역과 같은 slug, 상태는 open이나 처리 결과, 당시 글은 앞 200자(이모지를 자르지 않음)")
    void 받은_신고() {
        AdminMemberAccusesResponse result = adminMemberService.getReceivedAccuses(writer, 0, 10);
        Map<Long, AdminReceivedAccuseResponse> byId = result.accuses().content().stream()
                .collect(Collectors.toMap(AdminReceivedAccuseResponse::id, accuse -> accuse));

        assertThat(List.of(result.total(), result.open(), result.actioned(), result.adMarked()))
                .containsExactly(3L, 1L, 1L, 0L);
        assertThat(byId).containsOnlyKeys(opinion, comment, review);
        assertThat(byId.get(opinion).type()).isEqualTo("meme-interpretations");
        assertThat(byId.get(opinion).status()).isEqualTo("open");
        assertThat(byId.get(opinion).reason()).isEqualTo("hate");
        // 200번째 글자가 이모지의 앞 반쪽이라 그 앞에서 자른다
        assertThat(byId.get(opinion).contentPreview()).isEqualTo("가".repeat(199) + "…");
        assertThat(byId.get(comment).type()).isEqualTo("meme-comments");
        assertThat(byId.get(comment).status()).isEqualTo("hidden");
        assertThat(byId.get(comment).contentPreview()).isEqualTo("짧은 댓글");
        assertThat(byId.get(review).type()).isEqualTo("rating-reviews");
        assertThat(byId.get(review).status()).isEqualTo("dismissed");
        assertThat(byId.get(review).contentPreview()).isNull();
    }

    @Test
    @DisplayName("신고받은 적 없는 회원은 0건, 탈퇴 회원도 볼 수 있고, 없는 회원이면 MEMBER_NOT_FOUND")
    void 회원_상태() {
        AdminMemberAccusesResponse none = adminMemberService.getReceivedAccuses(reporter, 0, 10);
        assertThat(none.total()).isZero();
        assertThat(none.accuses().content()).isEmpty();

        memberService.withdraw(writer, "encoded", Instant.now());
        assertThat(adminMemberService.getReceivedAccuses(writer, 0, 10).total()).isEqualTo(3);

        assertThatThrownBy(() -> adminMemberService.getReceivedAccuses(-1L, 0, 10))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
    }
}
