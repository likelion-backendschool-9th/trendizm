package com.trendizm.backend.admin.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.rating.domain.entity.Rating;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccuseTargetTypeTest {

    @Test
    @DisplayName("테이블 이름은 각 도메인 엔티티의 TABLE_NAME과 같다 (admin은 엔티티를 참조할 수 없어 값을 적어 둔다)")
    void 테이블_이름() {
        Map<AccuseTargetType, String> expected = Map.of(
                AccuseTargetType.MEME, Meme.TABLE_NAME,
                AccuseTargetType.MEME_INTERPRETATION, MemeInterpretation.TABLE_NAME,
                AccuseTargetType.MEME_COMMENT, MemeComment.TABLE_NAME,
                AccuseTargetType.ITEM_QUESTION, ItemQuestion.TABLE_NAME,
                AccuseTargetType.ITEM_RECOMMENDATION, Item.TABLE_NAME,
                AccuseTargetType.ITEM_COMMENT, ItemComment.TABLE_NAME,
                AccuseTargetType.RATING_REVIEW, Rating.TABLE_NAME);

        assertThat(expected).hasSize(AccuseTargetType.values().length);
        expected.forEach((type, tableName) -> assertThat(type.tableName()).as(type.name()).isEqualTo(tableName));
    }

    @Test
    @DisplayName("slug는 대소문자·앞뒤 공백을 무시하고, 테이블 이름이나 없는 값은 받지 않는다")
    void slug() {
        assertThat(AccuseTargetType.fromSlug(" Meme-Comments ")).contains(AccuseTargetType.MEME_COMMENT);
        assertThat(AccuseTargetType.fromSlug("meme_comments")).isEmpty();
        assertThat(AccuseTargetType.fromSlug("comments")).isEmpty();
        assertThat(AccuseTargetType.fromSlug(null)).isEmpty();
        assertThat(AccuseTargetType.fromTableName("items")).contains(AccuseTargetType.ITEM_RECOMMENDATION);
    }
}
