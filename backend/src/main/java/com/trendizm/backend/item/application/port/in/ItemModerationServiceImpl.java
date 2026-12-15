package com.trendizm.backend.item.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemAccuseTargetResponse;
import com.trendizm.backend.item.application.dto.ItemActivityCountsResponse;
import com.trendizm.backend.item.application.dto.ItemMemberActivityResponse;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemModerationServiceImpl implements ItemModerationService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final ItemQuestionRepository questionRepository;
    private final ItemRepository itemRepository;
    private final ItemCommentRepository commentRepository;
    private final ItemCommentLikeRepository commentLikeRepository;
    /** 호출 방향은 item → accuse만이다 */
    private final AccuseService accuseService;

    @Override
    public List<ItemAccuseTargetResponse> getQuestionTargets(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        return questionRepository.findByIdIn(questionIds).stream()
                .map(question -> new ItemAccuseTargetResponse(question.getId(), question.getUserId(), question.getTitle(),
                        question.getContent(), question.getStatus().name().toLowerCase(Locale.ROOT),
                        question.getId(), question.getTitle(), isHidden(question), null, null))
                .toList();
    }

    @Override
    public List<ItemAccuseTargetResponse> getRecommendationTargets(Collection<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return List.of();
        }
        List<Item> items = itemRepository.findByIdIn(itemIds);
        Map<Long, ItemQuestion> questions = questionsById(items.stream().map(Item::getQuestionId).toList());
        return items.stream()
                .map(item -> new ItemAccuseTargetResponse(item.getId(), item.getUserId(), item.getTitle(),
                        item.getDescription(), status(item), item.getQuestionId(),
                        titleOf(questions.get(item.getQuestionId())), isHidden(questions.get(item.getQuestionId())),
                        null, recommendation(item)))
                .toList();
    }

    @Override
    public List<ItemAccuseTargetResponse> getCommentTargets(Collection<Long> commentIds) {
        if (commentIds.isEmpty()) {
            return List.of();
        }
        List<ItemComment> comments = commentRepository.findByIdIn(commentIds);
        Map<Long, ItemQuestion> questions = questionsById(comments.stream().map(ItemComment::getQuestionId).toList());
        return comments.stream()
                .map(comment -> new ItemAccuseTargetResponse(comment.getId(), comment.getUserId(), null, comment.getContent(),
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
    public Map<Long, ItemActivityCountsResponse> getActivityCounts(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> questions = toMap(questionRepository.countGroupByUserId(memberIds));
        Map<Long, Long> recommendations = toMap(itemRepository.countGroupByUserId(memberIds));
        Map<Long, Long> comments = toMap(commentRepository.countGroupByUserId(memberIds));
        return memberIds.stream().distinct().collect(Collectors.toMap(Function.identity(), id ->
                new ItemActivityCountsResponse(questions.getOrDefault(id, 0L), recommendations.getOrDefault(id, 0L),
                        comments.getOrDefault(id, 0L))));
    }

    @Override
    public PageResponse<ItemMemberActivityResponse> getMemberQuestions(Long memberId, int page, int size) {
        Page<ItemQuestion> questions = questionRepository.findByUserId(memberId, latest(page, size));
        return PageResponse.from(questions, question -> new ItemMemberActivityResponse(question.getId(), question.getCreatedAt(),
                question.getTitle(), question.getContent(), !question.isPublic(), question.getId(), question.getTitle(),
                question.isPublic()));
    }

    /** 추천 목록과 그 페이지의 질문 글을 한 번에 읽는다 */
    @Override
    public PageResponse<ItemMemberActivityResponse> getMemberRecommendations(Long memberId, int page, int size) {
        Page<Item> items = itemRepository.findByUserId(memberId, latest(page, size));
        Map<Long, ItemQuestion> questions = questionsById(items.getContent().stream().map(Item::getQuestionId).distinct().toList());
        return PageResponse.from(items, item -> {
            ItemQuestion question = questions.get(item.getQuestionId());
            boolean hidden = !item.isPublic();
            return new ItemMemberActivityResponse(item.getId(), item.getCreatedAt(), item.getTitle(), item.getDescription(),
                    hidden, item.getQuestionId(), question == null ? "" : question.getTitle(),
                    !hidden && question != null && question.isPublic());
        });
    }

    /** 댓글 목록과 그 페이지의 질문 글을 한 번에 읽는다 */
    @Override
    public PageResponse<ItemMemberActivityResponse> getMemberComments(Long memberId, int page, int size) {
        Page<ItemComment> comments = commentRepository.findByUserIdAndDeletedAtIsNull(memberId, latest(page, size));
        Map<Long, ItemQuestion> questions = questionsById(
                comments.getContent().stream().map(ItemComment::getQuestionId).distinct().toList());
        return PageResponse.from(comments, comment -> {
            ItemQuestion question = questions.get(comment.getQuestionId());
            return new ItemMemberActivityResponse(comment.getId(), comment.getCreatedAt(), null, comment.getContent(),
                    false, comment.getQuestionId(), question == null ? "" : question.getTitle(),
                    question != null && question.isPublic());
        });
    }

    private static Pageable latest(int page, int size) {
        return PageRequest.of(page, size, LATEST_FIRST);
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }

    private static ItemAccuseTargetResponse.Recommendation recommendation(Item item) {
        return new ItemAccuseTargetResponse.Recommendation(item.getSeller(), item.getLinkUrl(), item.getImageUrl(),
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
