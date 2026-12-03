package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.dto.AdminContentModeratedEvent;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.admin.domain.enums.AdminModerationReason;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.ItemAccuseTarget;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.dto.MemeAccuseTarget;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.rating.application.dto.RatingAccuseTarget;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import com.trendizm.backend.rating.application.port.RatingService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 숨김·삭제를 대상 종류에 맞는 도메인으로 나눠 준다.
 * 밈은 lookup이 사유를 받아 작성자 알림 이벤트까지 발행한다. 아이템·평점은 사유를 받지 않으므로, 여기서 처리 전 상태와 작성자를 읽어 두고
 * 실제로 숨김·삭제 상태가 바뀐 경우에만 AdminContentModeratedEvent를 발행한다(이미 숨긴 글을 다시 숨기면 알림이 없다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminModerationServiceImpl implements AdminModerationService {

    private static final String HIDDEN = "hidden";
    private static final String DELETED = "deleted";

    private final MemeModerationService memeModerationService;
    private final ItemService itemService;
    private final ItemModerationService itemModerationService;
    private final RatingService ratingService;
    private final RatingModerationService ratingModerationService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void changeVisibility(String type, Long targetId, boolean hidden, String reason) {
        AccuseTargetType targetType = parseType(type);
        if (hidden) {
            requireReason(reason);
        }
        switch (targetType) {
            case MEME -> memeModerationService.changeMemeVisibility(targetId, hidden, reason);
            case MEME_INTERPRETATION -> memeModerationService.changeInterpretationVisibility(targetId, hidden, reason);
            case ITEM_QUESTION -> {
                Long author = hidden ? itemAuthorUnless(itemModerationService.getQuestionTargets(List.of(targetId)), HIDDEN)
                        : null;
                itemService.changeQuestionVisibility(targetId, !hidden);
                publishModerated(targetType, targetId, author, HIDDEN, reason);
            }
            case ITEM_RECOMMENDATION -> {
                Long author = hidden
                        ? itemAuthorUnless(itemModerationService.getRecommendationTargets(List.of(targetId)), HIDDEN)
                        : null;
                itemService.changeRecommendationVisibility(targetId, !hidden);
                publishModerated(targetType, targetId, author, HIDDEN, reason);
            }
            case RATING_REVIEW -> {
                Long author = hidden ? reviewAuthorUnlessHidden(targetId) : null;
                ratingService.changeReviewVisibility(targetId, !hidden);
                publishModerated(targetType, targetId, author, HIDDEN, reason);
            }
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
        AccuseTargetType targetType = parseType(type);
        requireReason(reason);
        switch (targetType) {
            case MEME_COMMENT -> memeModerationService.deleteComment(commentId, reason);
            case ITEM_COMMENT -> {
                Long author = itemAuthorUnless(itemModerationService.getCommentTargets(List.of(commentId)), DELETED);
                itemModerationService.deleteComment(commentId);
                publishModerated(targetType, commentId, author, DELETED, reason);
            }
            default -> throw new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
    }

    @Override
    @Transactional
    public void changeAdminAd(Long itemId, boolean marked) {
        itemModerationService.changeAdminAd(itemId, marked);
    }

    /** 처리 전 대상이 이미 그 상태(숨김·삭제)가 아니면 작성자 id, 이미 그 상태이거나 없으면 null(알림 없음) */
    private static Long itemAuthorUnless(List<ItemAccuseTarget> targets, String status) {
        return targets.stream().filter(target -> !status.equals(target.status()))
                .map(ItemAccuseTarget::authorId).findFirst().orElse(null);
    }

    /** 평점 후기의 status는 후기 자신이 숨김일 때만 hidden이다(콘텐츠만 숨김이면 content_hidden이라 후기 숨김은 바뀐 것이다) */
    private Long reviewAuthorUnlessHidden(Long reviewId) {
        return ratingModerationService.getReviewTargets(List.of(reviewId)).stream()
                .filter(target -> !HIDDEN.equals(target.status()))
                .map(RatingAccuseTarget::authorId).findFirst().orElse(null);
    }

    /** 작성자를 알 때만(상태가 실제로 바뀌었을 때만) 알림 이벤트를 발행한다. 커밋된 뒤 notification이 받는다 */
    private void publishModerated(AccuseTargetType type, Long targetId, Long authorId, String action, String reason) {
        if (authorId == null) {
            return;
        }
        AdminModerationReason parsed = AdminModerationReason.fromSlug(reason).orElseThrow();
        eventPublisher.publishEvent(new AdminContentModeratedEvent(type.tableName(), targetId, authorId, action,
                parsed.slug(), parsed.label()));
    }

    /** 대상 종류와 상관없이 같은 사유만 받는다 */
    private static void requireReason(String reason) {
        if (AdminModerationReason.fromSlug(reason).isEmpty()) {
            throw new BusinessException(AdminErrorCode.ADMIN_INVALID_MODERATION_REASON);
        }
    }

    private static AccuseTargetType parseType(String type) {
        return AccuseTargetType.fromSlug(type)
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE));
    }
}
