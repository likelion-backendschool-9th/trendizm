package com.trendizm.backend.item.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminStatsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummaryResponse;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAdminService;
import com.trendizm.backend.item.application.port.out.ItemCommentRepository;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.external.ItemQuestionStatusCount;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
public class ItemAdminServiceImpl implements ItemAdminService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final ItemQuestionRepository questionRepository;
    private final ItemRepository itemRepository;
    private final ItemCommentRepository commentRepository;

    /** 질문 글을 한 페이지 가져온 뒤 그 글들의 추천·댓글 수를 한 번에 센다(쿼리 4번: 목록, 전체 수, 추천 수, 댓글 수) */
    @Override
    public PageResponse<ItemQuestionAdminSummaryResponse> getQuestions(String status, String category, String keyword,
                                                                       int page, int size) {
        return toSummaries(findQuestions(parseStatuses(status), parseCategory(category),
                keyword == null ? "" : keyword.strip(), PageRequest.of(page, size, LATEST_FIRST)));
    }

    @Override
    public PageResponse<ItemQuestionAdminSummaryResponse> getQuestionsIn(Collection<Long> ids, String category,
                                                                         String keyword, int page, int size) {
        ItemCategory parsedCategory = parseCategory(category);
        Pageable pageable = PageRequest.of(page, size, LATEST_FIRST);
        if (ids.isEmpty()) {
            return toSummaries(Page.empty(pageable));
        }
        String title = keyword == null ? "" : keyword.strip();
        if (parsedCategory == null) {
            return toSummaries(title.isEmpty()
                    ? questionRepository.findByIdIn(ids, pageable)
                    : questionRepository.findByIdInAndTitleContainingIgnoreCase(ids, title, pageable));
        }
        return toSummaries(title.isEmpty()
                ? questionRepository.findByIdInAndCategory(ids, parsedCategory, pageable)
                : questionRepository.findByIdInAndCategoryAndTitleContainingIgnoreCase(ids, parsedCategory, title,
                        pageable));
    }

    private PageResponse<ItemQuestionAdminSummaryResponse> toSummaries(Page<ItemQuestion> questions) {
        List<Long> ids = questions.map(ItemQuestion::getId).getContent();
        Map<Long, Long> recommendations = ids.isEmpty() ? Map.of() : toMap(itemRepository.countGroupByQuestionId(ids));
        Map<Long, Long> comments = ids.isEmpty() ? Map.of() : toMap(commentRepository.countGroupByQuestionId(ids));
        return PageResponse.from(questions, question -> new ItemQuestionAdminSummaryResponse(
                question.getId(),
                question.getUserId(),
                question.getTitle(),
                preview(question.getContent()),
                question.getCategory().getSlug(),
                question.getCategory().getLabel(),
                question.getSubcategory().getLabel(),
                question.getStatus().name().toLowerCase(Locale.ROOT),
                recommendations.getOrDefault(question.getId(), 0L),
                comments.getOrDefault(question.getId(), 0L),
                question.getViewCount(),
                question.getCreatedAt()));
    }

    @Override
    public ItemQuestionAdminStatsResponse getStats() {
        Map<ItemQuestionStatus, Long> counts = questionRepository.countGroupByStatus().stream()
                .collect(Collectors.toMap(ItemQuestionStatusCount::status, ItemQuestionStatusCount::count));
        long visible = counts.getOrDefault(ItemQuestionStatus.PUBLIC, 0L);
        long hidden = counts.getOrDefault(ItemQuestionStatus.HIDDEN, 0L);
        return new ItemQuestionAdminStatsResponse(visible + hidden, visible, hidden);
    }

    private Page<ItemQuestion> findQuestions(Collection<ItemQuestionStatus> statuses, ItemCategory category,
                                             String title, Pageable pageable) {
        // 빈 검색어는 모든 제목에 들어 있는 것으로 나오므로 아예 거르지 않는다
        if (category == null) {
            return title.isEmpty()
                    ? questionRepository.findByStatusIn(statuses, pageable)
                    : questionRepository.findByStatusInAndTitleContainingIgnoreCase(statuses, title, pageable);
        }
        return title.isEmpty()
                ? questionRepository.findByStatusInAndCategory(statuses, category, pageable)
                : questionRepository.findByStatusInAndCategoryAndTitleContainingIgnoreCase(statuses, category, title,
                        pageable);
    }

    private static Collection<ItemQuestionStatus> parseStatuses(String status) {
        return switch (status == null ? "" : status.strip().toLowerCase(Locale.ROOT)) {
            case "all" -> List.of(ItemQuestionStatus.values());
            case "public" -> List.of(ItemQuestionStatus.PUBLIC);
            case "hidden" -> List.of(ItemQuestionStatus.HIDDEN);
            default -> throw new BusinessException(ItemErrorCode.ITEM_INVALID_STATUS_FILTER);
        };
    }

    /** 비었으면 전체(null) */
    private static ItemCategory parseCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return ItemCategory.fromSlug(category.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_CATEGORY));
    }

    /** 이모지(UTF-16 두 칸)를 반으로 자르지 않는다 */
    private static String preview(String content) {
        int max = ItemQuestionAdminSummaryResponse.PREVIEW_LENGTH;
        if (content == null || content.length() <= max) {
            return content;
        }
        int end = Character.isHighSurrogate(content.charAt(max - 1)) ? max - 1 : max;
        return content.substring(0, end) + "…";
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }
}
