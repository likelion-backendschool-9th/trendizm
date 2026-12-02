package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.dto.MemeAccuseTarget;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.rating.application.port.RatingService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminModerationServiceImpl implements AdminModerationService {

    private final MemeModerationService memeModerationService;
    private final ItemService itemService;
    private final ItemModerationService itemModerationService;
    private final RatingService ratingService;

    @Override
    @Transactional
    public void changeVisibility(String type, Long targetId, boolean hidden, String reason) {
        switch (parseType(type)) {
            case MEME -> memeModerationService.changeMemeVisibility(targetId, hidden, reason);
            case MEME_INTERPRETATION -> memeModerationService.changeInterpretationVisibility(targetId, hidden, reason);
            case ITEM_QUESTION -> itemService.changeQuestionVisibility(targetId, !hidden);
            case ITEM_RECOMMENDATION -> itemService.changeRecommendationVisibility(targetId, !hidden);
            case RATING_REVIEW -> ratingService.changeReviewVisibility(targetId, !hidden);
            default -> throw new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
    }

    /** 경고는 단어 단위라 문서의 단어를 찾아 넘긴다 */
    @Override
    @Transactional
    public void changeWarning(Long memeId, boolean warned) {
        List<MemeAccuseTarget> memes = memeModerationService.getMemeTargets(List.of(memeId));
        if (memes.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ADMIN_TARGET_NOT_FOUND);
        }
        memeModerationService.changeWordStatus(memes.getFirst().word(), warned ? "warned" : "public");
    }

    @Override
    @Transactional
    public void deleteComment(String type, Long commentId, String reason) {
        switch (parseType(type)) {
            case MEME_COMMENT -> memeModerationService.deleteComment(commentId, reason);
            case ITEM_COMMENT -> itemModerationService.deleteComment(commentId);
            default -> throw new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
    }

    @Override
    @Transactional
    public void changeAdminAd(Long itemId, boolean marked) {
        itemModerationService.changeAdminAd(itemId, marked);
    }

    private static AccuseTargetType parseType(String type) {
        return AccuseTargetType.fromSlug(type)
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE));
    }
}
