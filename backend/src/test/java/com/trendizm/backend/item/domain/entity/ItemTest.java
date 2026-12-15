package com.trendizm.backend.item.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ItemTest {

    @Test
    @DisplayName("열람 가격은 기본 100P이고, 태그가 없으면 빈 목록이다")
    void 기본값() {
        Item item = Item.create(1L, 2L, "양말", null, null, null, "설명", null, null, List.of(ItemAdDisclosure.NONE), null, null);

        assertThat(item.getUnlockPrice()).isEqualTo(100);
        assertThat(item.getTags()).isEmpty();
    }

    @Test
    @DisplayName("넘긴 태그 목록을 나중에 바꿔도 아이템 태그는 바뀌지 않는다")
    void 태그_복사() {
        List<String> tags = new ArrayList<>(List.of("화이트"));
        Item item = Item.create(1L, 2L, "양말", null, null, tags, "설명", null, null, List.of(ItemAdDisclosure.NONE), null, null);

        tags.add("폭신한 재질");

        assertThat(item.getTags()).containsExactly("화이트");
    }

    @Test
    @DisplayName("등록자인지 확인한다. 로그인하지 않았으면(null) 등록자가 아니다")
    void 등록자() {
        Item item = Item.create(1L, 2L, "양말", null, null, null, "설명", null, null, List.of(ItemAdDisclosure.NONE), null, null);

        assertThat(item.isOwnedBy(2L)).isTrue();
        assertThat(item.isOwnedBy(3L)).isFalse();
        assertThat(item.isOwnedBy(null)).isFalse();
    }

    @Test
    @DisplayName("등록자 연령대·성별을 저장한다. 칼럼 길이(10자)를 넘는 값은 저장하지 않는다(null)")
    void 등록자_연령대_성별() {
        Item item = Item.create(1L, 2L, "양말", null, null, null, "설명", null, null, List.of(ItemAdDisclosure.NONE),
                "20대 초반", "여성");
        Item tooLong = Item.create(1L, 2L, "양말", null, null, null, "설명", null, null, List.of(ItemAdDisclosure.NONE),
                "열한글자가넘는연령대값입니다", null);

        assertThat(item.getTargetAgeGroup()).isEqualTo("20대 초반");
        assertThat(item.getTargetGender()).isEqualTo("여성");
        assertThat(tooLong.getTargetAgeGroup()).isNull();
    }
}
