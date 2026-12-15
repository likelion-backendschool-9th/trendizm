package com.trendizm.backend.accuse.application;

import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.domain.entity.Meme;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AccuseServiceTest {

    private static final String TARGET = "memes";
    private static final Long MEME_ID = 10L;
    private static final Long USER = 1L;
    private static final Long OTHER_USER = 2L;
    /** 신고 대상의 작성자 */
    private static final Long OWNER = 99L;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private static CreateAccuseCommand command(Long userId, String reason, String description) {
        return new CreateAccuseCommand(TARGET, MEME_ID, OWNER, userId, reason, description);
    }

    @Test
    @DisplayName("신고를 저장하고 사유는 slug로 돌려준다. 대상 테이블·대상 id·신고받은 회원은 저장만 하고 응답에는 넣지 않는다. 처리 대기 중으로 시작한다")
    void 신고_저장() {
        LookupMemeAccusesResponse saved = accuseService.accuseLookupMeme(command(USER, "hate", "특정 지역을 비하하는 단어입니다."));

        assertThat(saved.id()).isNotNull();
        assertThat(saved.reason()).isEqualTo("hate");
        assertThat(saved.description()).isEqualTo("특정 지역을 비하하는 단어입니다.");
        assertThat(saved.createdAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT target || ',' || target_id || ',' || reason || ',' || user_id FROM accuses WHERE id = ?",
                String.class, saved.id()))
                .isEqualTo("memes," + MEME_ID + ",HATE," + USER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT target_user_id FROM accuses WHERE id = ?", Long.class, saved.id())).isEqualTo(OWNER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT closed_at IS NULL FROM accuses WHERE id = ?", Boolean.class, saved.id())).isTrue();
    }

    @Test
    @DisplayName("사유는 대소문자·앞뒤 공백을 무시하고, 기타가 아니면 내용 없이 신고할 수 있다")
    void 사유_slug() {
        assertThat(accuseService.accuseLookupMeme(command(USER, " SEXUAL ", null)).reason()).isEqualTo("sexual");
        assertThat(accuseService.accuseLookupMeme(
                new CreateAccuseCommand(TARGET, 11L, OWNER, USER, "Ad", "   ")).description())
                .isNull();
    }

    @Test
    @DisplayName("허위 정보(false_info) 사유로 신고할 수 있다")
    void 허위_정보() {
        assertThat(accuseService.accuseLookupMeme(command(USER, "false_info", null)).reason()).isEqualTo("false_info");
    }

    @Test
    @DisplayName("대상의 작성자가 자기 글을 신고하면 ACCUSE_OWN_TARGET이고 저장하지 않는다")
    void 자기_글_신고() {
        assertError(() -> accuseService.accuseLookupMeme(command(OWNER, "hate", null)),
                AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class)).isZero();
    }

    @Test
    @DisplayName("작성자를 알 수 없는 대상(탈퇴 등으로 null)은 누구나 신고할 수 있고, 신고받은 회원은 null로 저장된다")
    void 작성자_없는_대상() {
        Long id = accuseService.accuseLookupMeme(
                new CreateAccuseCommand(TARGET, MEME_ID, null, USER, "hate", null)).id();

        assertThat(id).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT target_user_id IS NULL FROM accuses WHERE id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    @DisplayName("없는 사유면 ACCUSE_INVALID_REASON")
    void 없는_사유() {
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "spam", null)),
                AccuseErrorCode.ACCUSE_INVALID_REASON);
        assertError(() -> accuseService.accuseLookupMeme(command(USER, null, null)),
                AccuseErrorCode.ACCUSE_INVALID_REASON);
    }

    @Test
    @DisplayName("기타인데 내용이 없거나 공백뿐이면 ACCUSE_DESCRIPTION_REQUIRED")
    void 기타_내용_필수() {
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "etc", null)),
                AccuseErrorCode.ACCUSE_DESCRIPTION_REQUIRED);
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "etc", " \n ")),
                AccuseErrorCode.ACCUSE_DESCRIPTION_REQUIRED);

        assertThat(accuseService.accuseLookupMeme(command(USER, "etc", "도배 글입니다")).description()).isEqualTo("도배 글입니다");
    }

    @Test
    @DisplayName("요청 DTO 검사를 거치지 않고 불러도 보이는 글자가 없는 내용(폭 없는 문자·한글 채움 문자 등)은 쓰지 않은 것으로 본다")
    void 보이는_글자_없는_내용() {
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "etc", "\u200B\u3164\u00A0")),
                AccuseErrorCode.ACCUSE_DESCRIPTION_REQUIRED);

        assertThat(accuseService.accuseLookupMeme(command(USER, "hate", "\u200B")).description()).isNull();
    }

    @Test
    @DisplayName("요청 DTO 검사를 거치지 않고 불러도 내용에 제어 문자(NULL 문자 등)가 있으면 ACCUSE_DESCRIPTION_INVALID이고 저장하지 않는다. 줄바꿈·탭은 받는다")
    void 제어_문자_내용() {
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "etc", "도배\u0000글")),
                AccuseErrorCode.ACCUSE_DESCRIPTION_INVALID);
        assertError(() -> accuseService.accuseLookupMeme(command(USER, "hate", "\u0000")),
                AccuseErrorCode.ACCUSE_DESCRIPTION_INVALID);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class)).isZero();

        assertThat(accuseService.accuseLookupMeme(command(USER, "etc", "첫 줄\n\t둘째 줄")).description())
                .isEqualTo("첫 줄\n\t둘째 줄");
    }

    @Test
    @DisplayName("내용은 앞뒤 공백을 지운 뒤 500자까지 받고, 넘으면 ACCUSE_DESCRIPTION_TOO_LONG")
    void 내용_길이() {
        assertThat(accuseService.accuseLookupMeme(command(USER, "etc", "  " + "가".repeat(500) + "  ")).description())
                .hasSize(500);
        assertError(() -> accuseService.accuseLookupMeme(command(OTHER_USER, "etc", "가".repeat(501))),
                AccuseErrorCode.ACCUSE_DESCRIPTION_TOO_LONG);
    }

    @Test
    @DisplayName("같은 사람이 같은 대상을 다시 신고하면 사유가 달라도 ACCUSE_ALREADY_EXISTS. 다른 사람·다른 대상·다른 테이블의 같은 id는 신고할 수 있다")
    void 중복_신고() {
        accuseService.accuseLookupMeme(command(USER, "hate", null));

        assertError(() -> accuseService.accuseLookupMeme(command(USER, "ad", null)),
                AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
        accuseService.accuseLookupMeme(command(OTHER_USER, "hate", null));
        accuseService.accuseLookupMeme(new CreateAccuseCommand(TARGET, MEME_ID + 1, OWNER, USER, "hate", null));
        accuseService.accuseLookupMeme(new CreateAccuseCommand("ratings", MEME_ID, OWNER, USER, "hate", null));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class)).isEqualTo(4);
    }

    @Test
    @DisplayName("관리자가 처리한 신고가 있어도 같은 사람은 다시 신고할 수 없다")
    void 처리된_뒤_재신고() {
        Long id = accuseService.accuseLookupMeme(command(USER, "hate", null)).id();
        jdbcTemplate.update("UPDATE accuses SET closed_at = CURRENT_TIMESTAMP WHERE id = ?", id);

        assertError(() -> accuseService.accuseLookupMeme(command(USER, "hate", null)),
                AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("대상 테이블 이름이 비었으면 호출한 도메인의 잘못이라 IllegalArgumentException이고 저장하지 않는다")
    void 빈_대상() {
        assertThatThrownBy(() -> accuseService.accuseLookupMeme(
                new CreateAccuseCommand(" ", MEME_ID, OWNER, USER, "hate", null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class)).isZero();
    }

    @Test
    @DisplayName("대상의 대기 신고만 모두 닫고 닫은 수를 돌려준다. 이미 닫힌 신고는 처음 처리 시각을 그대로 두고, 다른 대상은 건드리지 않는다")
    void 대기_신고_닫기() {
        Long first = accuseService.accuseLookupMeme(command(USER, "hate", null)).id();
        accuseService.accuseLookupMeme(command(OTHER_USER, "ad", null));
        Long closedBefore = accuseService.accuseLookupMeme(command(3L, "hate", null)).id();
        jdbcTemplate.update("UPDATE accuses SET closed_at = TIMESTAMP '2026-11-01 00:00:00' WHERE id = ?", closedBefore);
        Long otherTarget = accuseService.accuseLookupMeme(
                new CreateAccuseCommand(TARGET, MEME_ID + 1, OWNER, USER, "hate", null)).id();
        Long otherTable = accuseService.accuseLookupMeme(
                new CreateAccuseCommand("meme_comments", MEME_ID, OWNER, USER, "hate", null)).id();

        assertThat(accuseService.closeOpenAccuses(TARGET, MEME_ID, "hidden")).isEqualTo(2);
        assertThat(accuseService.closeOpenAccuses(TARGET, MEME_ID, "dismissed")).isZero();

        entityManager.flush();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = ? AND target_id = ? AND closed_at IS NULL",
                Long.class, TARGET, MEME_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT closed_at IS NOT NULL FROM accuses WHERE id = ?",
                Boolean.class, first)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE id = ?", String.class, first))
                .isEqualTo("HIDDEN");
        assertThat(jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE id = ?", String.class,
                closedBefore)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT CAST(closed_at AS DATE) FROM accuses WHERE id = ?",
                String.class, closedBefore)).isEqualTo("2026-11-01");
        for (Long id : new Long[] {otherTarget, otherTable}) {
            assertThat(jdbcTemplate.queryForObject("SELECT closed_at IS NULL FROM accuses WHERE id = ?",
                    Boolean.class, id)).isTrue();
        }
        assertThat(accuseService.closeOpenAccuses("ratings", 999L, "dismissed")).isZero();
    }

    @Test
    @DisplayName("대기 신고 3건을 닫으면 3을 돌려주고, 3건 모두 처리 시각과 처리가 채워진다")
    void 대기_신고_세_건() {
        Long first = accuseService.accuseLookupMeme(command(USER, "hate", null)).id();
        Long second = accuseService.accuseLookupMeme(command(OTHER_USER, "ad", null)).id();
        Long third = accuseService.accuseLookupMeme(command(3L, "sexual", null)).id();

        assertThat(accuseService.closeOpenAccuses(TARGET, MEME_ID, "hidden")).isEqualTo(3);

        entityManager.flush();
        for (Long id : new Long[] {first, second, third}) {
            assertThat(jdbcTemplate.queryForObject("SELECT closed_at IS NOT NULL FROM accuses WHERE id = ?",
                    Boolean.class, id)).isTrue();
            assertThat(jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE id = ?", String.class, id))
                    .isEqualTo("HIDDEN");
        }
    }

    @Test
    @DisplayName("이미 숨김으로 닫힌 신고와 대기 신고가 섞여 있으면 대기 신고만 닫고, 닫힌 신고의 처리와 시각은 그대로다")
    void 이미_닫힌_신고_유지() {
        Long closed = accuseService.accuseLookupMeme(command(USER, "hate", null)).id();
        jdbcTemplate.update("""
                UPDATE accuses SET closed_at = TIMESTAMP '2026-11-01 00:00:00', close_action = 'HIDDEN' WHERE id = ?
                """, closed);
        Long open = accuseService.accuseLookupMeme(command(OTHER_USER, "ad", null)).id();

        assertThat(accuseService.closeOpenAccuses(TARGET, MEME_ID, "dismissed")).isEqualTo(1);

        entityManager.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE id = ?", String.class, closed))
                .isEqualTo("HIDDEN");
        assertThat(jdbcTemplate.queryForObject("SELECT CAST(closed_at AS DATE) FROM accuses WHERE id = ?",
                String.class, closed)).isEqualTo("2026-11-01");
        assertThat(jdbcTemplate.queryForObject("SELECT close_action FROM accuses WHERE id = ?", String.class, open))
                .isEqualTo("DISMISSED");
        assertThat(jdbcTemplate.queryForObject("SELECT closed_at IS NOT NULL FROM accuses WHERE id = ?",
                Boolean.class, open)).isTrue();
    }

    @Test
    @DisplayName("대기 신고가 없으면 0을 돌려준다")
    void 대기_신고_없음() {
        assertThat(accuseService.closeOpenAccuses(TARGET, MEME_ID, "hidden")).isZero();
    }

    @Test
    @DisplayName("신고를 읽어 둔 뒤 같은 트랜잭션에서 닫고 다시 조회하면 닫힌 값이 보인다")
    void 닫은_뒤_다시_조회() {
        accuseService.accuseLookupMeme(command(USER, "hate", null));
        assertThat(accuseService.getOpenAccuses(TARGET, MEME_ID)).hasSize(1);

        accuseService.closeOpenAccuses(TARGET, MEME_ID, "hidden");

        assertThat(accuseService.getOpenAccuses(TARGET, MEME_ID)).isEmpty();
        assertThat(accuseService.getClosedAccuses(TARGET, MEME_ID)).singleElement()
                .satisfies(detail -> {
                    assertThat(detail.closeAction()).isEqualTo("hidden");
                    assertThat(detail.closedAt()).isNotNull();
                });
    }

    @Test
    @DisplayName("같은 트랜잭션에서 밈을 숨긴 뒤 신고를 닫아도 그 숨김이 저장된다")
    void 같은_트랜잭션_밈_숨김() {
        Meme meme = Meme.create("close-open-218", OWNER, "https://youtu.be/close218", "닫기");
        entityManager.persist(meme);
        entityManager.flush();
        accuseService.accuseLookupMeme(new CreateAccuseCommand(TARGET, meme.getId(), OWNER, USER, "hate", null));

        meme.hide();
        assertThat(accuseService.closeOpenAccuses(TARGET, meme.getId(), "auto_hidden")).isEqualTo(1);

        entityManager.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM memes WHERE id = ?", String.class, meme.getId()))
                .isEqualTo("HIDDEN");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT close_action FROM accuses WHERE target = ? AND target_id = ?",
                String.class, TARGET, meme.getId())).isEqualTo("AUTO_HIDDEN");
    }

    @Test
    @DisplayName("처리 값이 정해진 slug가 아니면 부른 쪽의 잘못이라 IllegalArgumentException이고 신고를 닫지 않는다")
    void 잘못된_처리() {
        accuseService.accuseLookupMeme(command(USER, "hate", null));

        for (String action : new String[] {"hide", "HIDDEN_X", "", null}) {
            assertThatThrownBy(() -> accuseService.closeOpenAccuses(TARGET, MEME_ID, action))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(accuseService.getOpenAccuses(TARGET, MEME_ID)).hasSize(1);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }

    @Test
    @DisplayName("getAccusedTargetIds는 회원이 그 대상들 중 신고한 id만 돌려준다. 처리된 신고도 포함하고, 비로그인·빈 목록은 빈 집합")
    void 내가_신고한_대상() {
        accuseService.accuseLookupMeme(command(USER, "hate", null));
        accuseService.accuseLookupMeme(new CreateAccuseCommand(TARGET, 11L, OWNER, USER, "ad", null));
        accuseService.accuseLookupMeme(new CreateAccuseCommand(TARGET, 12L, OWNER, OTHER_USER, "ad", null));
        accuseService.accuseLookupMeme(new CreateAccuseCommand("other_table", 13L, OWNER, USER, "ad", null));
        accuseService.closeOpenAccuses(TARGET, 11L, "dismissed");

        assertThat(accuseService.getAccusedTargetIds(TARGET, List.of(MEME_ID, 11L, 12L, 13L), USER))
                .containsExactlyInAnyOrder(MEME_ID, 11L);
        assertThat(accuseService.getAccusedTargetIds(TARGET, List.of(MEME_ID, 11L), null)).isEmpty();
        assertThat(accuseService.getAccusedTargetIds(TARGET, List.of(), USER)).isEmpty();
    }
}
