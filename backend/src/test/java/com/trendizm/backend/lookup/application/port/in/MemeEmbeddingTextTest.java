package com.trendizm.backend.lookup.application.port.in;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** embeddingText만 본다. Gemini를 부르지 않는다 */
class MemeEmbeddingTextTest {

    private static final String WITHOUT_EXAMPLES = """
            단어: 럭키비키
            제목: 원영적 사고 모음
            의견:
            - 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말
            - 운이 좋다: 럭키에서 왔다
            - 아이돌 말투: 원영이 쓴 말""";

    @Test
    @DisplayName("예문이 없는 문서의 임베딩 글은 예문 칸을 넣기 전과 한 글자도 다르지 않다")
    void 예문_없으면_글이_같다() {
        Meme meme = Meme.create("럭키비키", 1L, "https://youtu.be/lucky01", "원영적 사고 모음");
        List<MemeInterpretation> opinions = List.of(
                opinion(3L, "아이돌 말투", "원영이 쓴 말", null),
                opinion(1L, "긍정적으로 생각하기", "안 좋은 일도 좋게 보는 말", List.of()),
                opinion(2L, "운이 좋다", "럭키에서 왔다", null));

        assertThat(MemeEmbeddingServiceImpl.embeddingText(meme, opinions)).isEqualTo(WITHOUT_EXAMPLES);
    }

    @Test
    @DisplayName("예문이 있는 의견만 의견 줄 뒤에 예문을 붙인다")
    void 예문이_있으면_뒤에_붙인다() {
        Meme meme = Meme.create("럭키비키", 1L, "https://youtu.be/lucky01", "원영적 사고 모음");
        List<MemeInterpretation> opinions = List.of(
                opinion(1L, "긍정적으로 생각하기", "안 좋은 일도 좋게 보는 말", null),
                opinion(2L, "운이 좋다", "럭키에서 왔다", List.of("오늘 럭키비키하다", "럭키비키하게 풀렸다")),
                opinion(3L, "아이돌 말투", "원영이 쓴 말", null));

        assertThat(MemeEmbeddingServiceImpl.embeddingText(meme, opinions)).isEqualTo("""
                단어: 럭키비키
                제목: 원영적 사고 모음
                의견:
                - 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말
                - 운이 좋다: 럭키에서 왔다
                  예문: 오늘 럭키비키하다
                  예문: 럭키비키하게 풀렸다
                - 아이돌 말투: 원영이 쓴 말""");
    }

    private static MemeInterpretation opinion(Long id, String meaning, String content, List<String> examples) {
        MemeInterpretation opinion = examples == null
                ? MemeInterpretation.create(1L, 2L, meaning, content)
                : MemeInterpretation.create(1L, 2L, meaning, content, examples);
        ReflectionTestUtils.setField(opinion, "id", id);
        return opinion;
    }
}
