package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminAutoHiddenEvent;
import com.trendizm.backend.admin.application.dto.AdminContentModeratedEvent;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.admin.domain.enums.AdminModerationReason;
import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.dto.MemeAccuseTarget;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.rating.application.port.RatingService;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 숨김·삭제를 대상 종류에 맞는 도메인으로 나눠 준다.
 * 밈은 lookup이 사유를 받아 작성자 알림 이벤트까지 발행한다. 아이템·평점은 사유를 받지 않으므로, item·rating이 대상을 잠그고
 * 처리하며 "이번 호출로 숨김·삭제됐으면 작성자 id"를 돌려주고, 그때만 여기서 AdminContentModeratedEvent를 발행한다.
 * 처리 전 상태를 여기서 미리 읽지 않는다. 미리 읽으면 같은 트랜잭션에 옛 엔티티가 남아 item의 잠금 뒤 판단을 가린다(#139 리뷰).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminModerationServiceImpl implements AdminModerationService {

    private static final String HIDDEN = "hidden";
    private static final String DELETED = "deleted";

    /** 신고 누적 자동 숨김(#210)으로 숨길 수 있는 대상. 숨김이 없는 댓글은 뺀다 */
    private static final Set<AccuseTargetType> AUTO_HIDE_TYPES = EnumSet.of(AccuseTargetType.MEME,
            AccuseTargetType.MEME_INTERPRETATION, AccuseTargetType.ITEM_QUESTION, AccuseTargetType.ITEM_RECOMMENDATION,
            AccuseTargetType.RATING_REVIEW);

    private final AccuseService accuseService;
    private final MemeModerationService memeModerationService;
    private final AiAnalysisService aiAnalysisService;
    private final ItemService itemService;
    private final ItemModerationService itemModerationService;
    private final RatingService ratingService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void changeVisibility(String type, Long targetId, boolean hidden, String reason) {
        AccuseTargetType targetType = parseType(type);
        if (hidden) {
            requireReason(reason);
        }
        switch (targetType) {
            case MEME -> {
                memeModerationService.changeMemeVisibility(targetId, hidden, reason);
                // 숨기면 AI가 표시한 문서는 관리자가 확인한 것으로 본다("AI 확인 필요"에서 빠진다)
                if (hidden) {
                    aiAnalysisService.checkMemeByModeration(targetId);
                }
            }
            case MEME_INTERPRETATION -> memeModerationService.changeInterpretationVisibility(targetId, hidden, reason);
            case ITEM_QUESTION -> itemService.changeQuestionVisibility(targetId, !hidden)
                    .ifPresent(author -> publishModerated(targetType, targetId, author, HIDDEN, reason));
            case ITEM_RECOMMENDATION -> itemService.changeRecommendationVisibility(targetId, !hidden)
                    .ifPresent(author -> publishModerated(targetType, targetId, author, HIDDEN, reason));
            case RATING_REVIEW -> ratingService.changeReviewVisibility(targetId, !hidden)
                    .ifPresent(author -> publishModerated(targetType, targetId, author, HIDDEN, reason));
            default -> throw new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
    }

    /**
     * 대기 신고를 먼저 "자동 숨김"으로 닫는다. 그다음 숨기면 도메인이 대기 신고를 "숨김"으로 닫으려 해도 이미 닫혀 있어,
     * 신고 내역에서 관리자가 직접 숨긴 것과 구별된다. 닫을 대기 신고가 없으면(이미 처리됨) 숨기지 않는다.
     * 신고가 커밋된 뒤 부르는 쪽(AccuseAutoHideListener)이 새 트랜잭션을 열어 부른다
     */
    @Override
    @Transactional
    public void autoHide(String target, Long targetId) {
        AccuseTargetType targetType = AccuseTargetType.fromTableName(target).orElse(null);
        if (targetType == null || !AUTO_HIDE_TYPES.contains(targetType)) {
            return;
        }
        int closed = accuseService.closeOpenAccuses(target, targetId, "auto_hidden");
        if (closed == 0) {
            return;
        }
        changeVisibility(targetType.slug(), targetId, true, AdminModerationReason.ACCUSE_PILE.slug());
        // 관리자가 자동으로 숨긴 글을 다시 확인하도록 알린다(#215). 작성자 알림은 위 숨김 처리가 보낸다
        eventPublisher.publishEvent(new AdminAutoHiddenEvent(target, targetId, closed));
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
        // 경고를 걸면 그 문서의 AI 표시는 확인한 것으로 본다(경고는 단어 단위지만 확인은 조치한 문서만)
        if (warned) {
            aiAnalysisService.checkMemeByModeration(memeId);
        }
    }

    @Override
    @Transactional
    public void deleteComment(String type, Long commentId, String reason) {
        AccuseTargetType targetType = parseType(type);
        requireReason(reason);
        switch (targetType) {
            case MEME_COMMENT -> memeModerationService.deleteComment(commentId, reason);
            case ITEM_COMMENT -> itemModerationService.deleteComment(commentId)
                    .ifPresent(author -> publishModerated(targetType, commentId, author, DELETED, reason));
            default -> throw new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED);
        }
    }

    @Override
    @Transactional
    public void changeAdminAd(Long itemId, boolean marked) {
        itemModerationService.changeAdminAd(itemId, marked);
    }

    /** 상태가 실제로 바뀌었을 때(item·rating이 작성자 id를 돌려줬을 때)만 부른다. 커밋된 뒤 notification이 받는다 */
    private void publishModerated(AccuseTargetType type, Long targetId, Long authorId, String action, String reason) {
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
