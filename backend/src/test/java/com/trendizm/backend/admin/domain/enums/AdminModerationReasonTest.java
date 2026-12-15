package com.trendizm.backend.admin.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.accuse.domain.enums.AccuseReason;
import com.trendizm.backend.lookup.domain.enums.ModerationReason;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminModerationReasonTest {

    @Test
    @DisplayName("밈 처리 사유(ModerationReason)와 값이 같고, 신고 사유(AccuseReason)에 자동 숨김 전용 '신고 누적'을 더한 값이다 "
            + "(admin은 다른 도메인 enum을 참조할 수 없어 값을 적어 둔다)")
    void 같은_값() {
        List<String> slugs = Arrays.stream(AdminModerationReason.values()).map(AdminModerationReason::slug).toList();

        assertThat(slugs.stream().filter(slug -> !slug.equals(AdminModerationReason.ACCUSE_PILE.slug())).toList())
                .containsExactlyElementsOf(Arrays.stream(AccuseReason.values()).map(AccuseReason::slug).toList());
        assertThat(slugs).containsExactlyElementsOf(
                Arrays.stream(ModerationReason.values()).map(ModerationReason::slug).toList());
    }

    @Test
    @DisplayName("화면 이름(label)이 밈 처리 사유와 같다. 아이템·평점 알림과 밈 알림의 사유 문구가 달라지지 않게 한다")
    void 같은_이름() {
        assertThat(Arrays.stream(AdminModerationReason.values()).map(AdminModerationReason::label).toList())
                .containsExactlyElementsOf(
                        Arrays.stream(ModerationReason.values()).map(ModerationReason::getLabel).toList());
    }

    @Test
    @DisplayName("slug는 대소문자·앞뒤 공백을 무시하고, 없는 값은 받지 않는다")
    void slug() {
        assertThat(AdminModerationReason.fromSlug(" False_Info ")).contains(AdminModerationReason.FALSE_INFO);
        assertThat(AdminModerationReason.fromSlug("spam")).isEmpty();
        assertThat(AdminModerationReason.fromSlug(null)).isEmpty();
    }
}
