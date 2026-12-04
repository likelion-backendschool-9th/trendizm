package com.trendizm.backend.item.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.ItemAccuseTarget;
import com.trendizm.backend.item.application.dto.ItemActivityCounts;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.out.CountByKey;
import com.trendizm.backend.item.application.port.out.ItemCommentLikeRepository;
import com.trendizm.backend.item.application.port.out.ItemCommentRepository;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemModerationServiceImpl implements ItemModerationService {

    private final ItemQuestionRepository questionRepository;
    private final ItemRepository itemRepository;
    private final ItemCommentRepository commentRepository;
    private final ItemCommentLikeRepository commentLikeRepository;
    /** 호출 방향은 item → accuse만이다 */
    private final AccuseService accuseService;

    @Override
    public List<ItemAccuseTarget> getQuestionTargets(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        return questionRepository.findByIdIn(questionIds).stream()
                .map(question -> new ItemAccuseTarget(question.getId(), question.getUserId(), question.getTitle(),
                        question.getContent(), question.getStatus().name().toLowerCase(Locale.ROOT),
                        question.getId(), question.getTitle(), isHidden(question), null, null))
                .toList();
    }

    @Override
    public List<ItemAccuseTarget> getRecommendationTargets(Collection<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return List.of();
        }
        List<Item> items = itemRepository.findByIdIn(itemIds);
        Map<Long, ItemQuestion> questions = questionsById(items.stream().map(Item::getQuestionId).toList());
        return items.stream()
                .map(item -> new ItemAccuseTarget(item.getId(), item.getUserId(), item.getTitle(),
                        item.getDescription(), status(item), item.getQuestionId(),
                        titleOf(questions.get(item.getQuestionId())), isHidden(questions.get(item.getQuestionId())),
                        null, recommendation(item)))
                .toList();
    }

    @Override
    public List<ItemAccuseTarget> getCommentTargets(Collection<Long> commentIds) {
        if (commentIds.isEmpty()) {
            return List.of();
        }
        List<ItemComment> comments = commentRepository.findByIdIn(commentIds);
        Map<Long, ItemQuestion> questions = questionsById(comments.stream().map(ItemComment::getQuestionId).toList());
        return comments.stream()
                .map(comment -> new ItemAccuseTarget(comment.getId(), comment.getUserId(), null, comment.getContent(),
                        comment.isDeleted() ? "deleted" : "public", comment.getQuestionId(),
                        titleOf(questions.get(comment.getQuestionId())),
                        isHidden(questions.get(comment.getQuestionId())),
                        comment.isDeleted() ? null : comment.getUpdatedAt(), null))
                .toList();
    }

    /** 작성자의 수정·삭제, 답글·공감과 겹치지 않게 댓글을 잠그고 지운다(ItemServiceImpl의 댓글 처리와 같다) */
    @Override
    @Transactional
    public Optional<Long> deleteComment(Long commentId) {
        ItemComment comment = commentRepository.findByIdForUpdate(commentId)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
        if (comment.isDeleted()) {
            // 작성자가 먼저 지운 댓글이다. 남은 신고만 닫는다
            if (accuseService.closeOpenAccuses(ItemComment.TABLE_NAME, comment.getId(), "deleted") == 0) {
                throw new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
            }
            return Optional.empty();
        }
        commentLikeRepository.deleteByCommentId(comment.getId());
        comment.markDeleted(LocalDateTime.now());
        accuseService.closeOpenAccuses(ItemComment.TABLE_NAME, comment.getId(), "deleted");
        return Optional.of(comment.getUserId());
    }

    @Override
    @Transactional
    public void changeAdminAd(Long itemId, boolean marked) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        if (marked) {
            item.markAdminAd();
            accuseService.closeOpenAccuses(Item.TABLE_NAME, item.getId(), "ad_marked");
        } else {
            item.unmarkAdminAd();
        }
    }

    @Override
    public Map<Long, ItemActivityCounts> getActivityCounts(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> questions = toMap(questionRepository.countGroupByUserId(memberIds));
        Map<Long, Long> recommendations = toMap(itemRepository.countGroupByUserId(memberIds));
        Map<Long, Long> comments = toMap(commentRepository.countGroupByUserId(memberIds));
        return memberIds.stream().distinct().collect(Collectors.toMap(Function.identity(), id ->
                new ItemActivityCounts(questions.getOrDefault(id, 0L), recommendations.getOrDefault(id, 0L),
                        comments.getOrDefault(id, 0L))));
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }

    private static ItemAccuseTarget.Recommendation recommendation(Item item) {
        return new ItemAccuseTarget.Recommendation(item.getSeller(), item.getLinkUrl(), item.getImageUrl(),
                item.getAdDisclosures().stream().map(ItemAdDisclosure::getSlug).toList());
    }

    private static String status(Item item) {
        if (!item.isPublic()) {
            return "hidden";
        }
        return item.isAdminAd() ? "ad_marked" : "public";
    }

    private Map<Long, ItemQuestion> questionsById(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return questionRepository.findByIdIn(questionIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(ItemQuestion::getId, Function.identity()));
    }

    private static boolean isHidden(ItemQuestion question) {
        return question != null && !question.isPublic();
    }

    private static String titleOf(ItemQuestion question) {
        return question == null ? null : question.getTitle();
    }
}
