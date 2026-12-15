package com.trendizm.backend.rating.application.dto.command;

import com.trendizm.backend.rating.domain.enums.Sentiment;

/**
 * 후기 작성·수정. 이 회원이 이 콘텐츠에 쓴 후기가 있으면 수정하고, 없으면 새로 만든다.
 * warning은 내용을 가릴 때 보여 줄 경고문이다. null이면 가리지 않는다(수정할 때 null을 보내면 가리기를 푼다)
 */
public record SaveRatingReviewCommand(Long contentId, Long userId, Sentiment sentiment, int score, String title,
                                      String body, Integer progress, String warning) {
}
