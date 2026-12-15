package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;

/**
 * 챗봇이 답변 근거로 쓰는 밈 문서 하나. 공개·경고 문서만 나온다.
 *
 * @param warned 관리자가 경고한 단어인지
 * @param opinions 신뢰도 상위 공개 의견(신뢰도 높은 순)
 */
public record MemeSource(
        Long id,
        String word,
        String title,
        String sourceUrl,
        boolean warned,
        List<Opinion> opinions
) {

    /** 임베딩과 답변 근거에 저장하는 대상 종류. 다른 도메인은 엔티티 상수를 참조할 수 없어 여기서 준다 */
    public static final String TARGET = Meme.TABLE_NAME;

    /** 동의·비동의 수는 임베딩 글에 넣지 않고 조회할 때의 최신 값을 쓴다(넣으면 투표마다 임베딩을 다시 만들게 된다) */
    public record Opinion(String meaning, String content, int agreeCount, int disagreeCount) {

        public static Opinion from(MemeInterpretation interpretation) {
            return new Opinion(interpretation.getMeaning(), interpretation.getContent(),
                    interpretation.getAgreeCount(), interpretation.getDisagreeCount());
        }
    }

    public static MemeSource of(Meme meme, List<Opinion> opinions) {
        return new MemeSource(meme.getId(), meme.getWord(), meme.getTitle(), meme.getSourceUrl(), meme.isWarned(),
                List.copyOf(opinions));
    }
}
