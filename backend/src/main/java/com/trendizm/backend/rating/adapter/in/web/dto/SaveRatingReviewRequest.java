package com.trendizm.backend.rating.adapter.in.web.dto;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 후기 작성·수정. sentiment는 like·dislike, progress(몇 회까지 봤는지)는 해당 없으면 비운다.
 * 예: { "sentiment": "like", "score": 5, "title": "최고", "body": "...", "progress": 8, "warning": "8화 결말 포함" }
 * warning(선택)을 보내면 화면에서 내용을 가리고 이 경고문을 보여 준다. 비우거나 빼면 가리지 않는다(수정 때 빼면 가리기를 푼다).
 * 제목·내용은 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)를 받지 않는다(TextPattern.NO_CONTROL).
 */
public record SaveRatingReviewRequest(
        @NotBlank(message = "좋아요/싫어요를 선택해 주세요.")
        String sentiment,

        @NotNull(message = "별점을 선택해 주세요.")
        @Min(value = 1, message = "별점은 1~5여야 합니다.")
        @Max(value = 5, message = "별점은 1~5여야 합니다.")
        Integer score,

        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 100, message = "제목은 100자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "제목에 쓸 수 없는 문자가 들어 있습니다.")
        String title,

        @NotBlank(message = "내용을 입력해 주세요.")
        @Size(max = 2000, message = "내용은 2000자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "내용에 쓸 수 없는 문자가 들어 있습니다.")
        String body,

        @PositiveOrZero(message = "시청 정도는 0 이상이어야 합니다.")
        Integer progress,

        @Size(max = 50, message = "경고문은 50자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "경고문에 쓸 수 없는 문자가 들어 있습니다.")
        String warning
) {

    /** sentiment가 like·dislike가 아니면 RATING_INVALID_SENTIMENT */
    public SaveRatingReviewCommand toCommand(Long contentId, Long userId) {
        Sentiment parsed = Sentiment.fromSlug(sentiment.strip())
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_INVALID_SENTIMENT));
        return new SaveRatingReviewCommand(contentId, userId, parsed, score, title.strip(), body.strip(), progress,
                warning);
    }
}
