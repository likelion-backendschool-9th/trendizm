package com.trendizm.backend.save.application.dto;

import com.trendizm.backend.item.application.dto.ItemQuestionSummaryResponse;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.rating.application.dto.RatingContentSummaryResponse;
import com.trendizm.backend.save.domain.entity.Save;
import java.time.LocalDateTime;

/**
 * 내 저장 목록의 한 줄. type은 item·rating·meme이고, 그 종류에 맞는 item·rating·meme 중 하나만 채워진다.
 * 대상이 숨겨졌거나 지워졌으면 available이 false이고 셋 다 null이다(화면은 "볼 수 없는 글"로 보이고 해제할 수 있게 한다).
 * 서비스에서 대상 정보를 묶음 조회로 채운다: from(save).withItem(...)
 * item의 추천 아이템 미리보기는 목록과 같이 항상 잠긴 상태다(이름·가격을 담지 않는다).
 */
public record SavedContentResponse(
        Long id,
        String type,
        Long targetId,
        LocalDateTime savedAt,
        boolean available,
        ItemQuestionSummaryResponse item,
        RatingContentSummaryResponse rating,
        MemeCardResponse meme
) {

    public static SavedContentResponse from(Save save) {
        return new SavedContentResponse(save.getId(), save.getTargetContent().getSlug(), save.getTargetId(),
                save.getCreatedAt(), false, null, null, null);
    }

    public SavedContentResponse withItem(ItemQuestionSummaryResponse item) {
        return new SavedContentResponse(id, type, targetId, savedAt, item != null, item, null, null);
    }

    public SavedContentResponse withRating(RatingContentSummaryResponse rating) {
        return new SavedContentResponse(id, type, targetId, savedAt, rating != null, null, rating, null);
    }

    public SavedContentResponse withMeme(MemeCardResponse meme) {
        return new SavedContentResponse(id, type, targetId, savedAt, meme != null, null, null, meme);
    }
}
