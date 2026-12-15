package com.trendizm.backend.save.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionSummaryResponse;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.rating.application.dto.RatingContentSummaryResponse;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.save.application.dto.SaveStatus;
import com.trendizm.backend.save.application.dto.SavedCount;
import com.trendizm.backend.save.application.dto.SaveTarget;
import com.trendizm.backend.save.application.dto.SavedContentQuery;
import com.trendizm.backend.save.application.dto.SavedContentResponse;
import com.trendizm.backend.save.application.exception.SaveErrorCode;
import com.trendizm.backend.save.application.port.SaveService;
import com.trendizm.backend.save.application.port.out.SaveRepository;
import com.trendizm.backend.save.domain.entity.Save;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SaveServiceImpl implements SaveService {

    private final SaveRepository saveRepository;
    private final ItemService itemService;
    private final RatingService ratingService;
    private final MemeService memeService;

    @Override
    public SaveStatus getStatus(SaveTarget target) {
        if (target.userId() == null) {
            return new SaveStatus(false);
        }
        return new SaveStatus(saveRepository.existsByUserIdAndTargetContentAndTargetId(
                target.userId(), target.targetContent(), target.targetId()));
    }

    @Override
    @Transactional
    public SaveStatus save(SaveTarget target) {
        Long userId = Objects.requireNonNull(target.userId(), "userId");
        if (!isVisible(target.targetContent(), target.targetId())) {
            throw new BusinessException(SaveErrorCode.SAVE_TARGET_NOT_FOUND);
        }
        saveRepository.insertIfAbsent(userId, target.targetContent().name(), target.targetId());
        return new SaveStatus(true);
    }

    @Override
    @Transactional
    public SaveStatus unsave(SaveTarget target) {
        Long userId = Objects.requireNonNull(target.userId(), "userId");
        saveRepository.deleteByUserIdAndTargetContentAndTargetId(userId, target.targetContent(), target.targetId());
        return new SaveStatus(false);
    }

    @Override
    public PageResponse<SavedContentResponse> getMySaves(SavedContentQuery query) {
        // 같은 시각에 저장한 줄도 순서가 매번 같도록 id로 한 번 더 정렬한다
        Pageable pageable = PageRequest.of(query.page(), query.size(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Save> saves = query.type() == null
                ? saveRepository.findByUserId(query.userId(), pageable)
                : saveRepository.findByUserIdAndTargetContent(query.userId(), query.type(), pageable);

        List<Save> rows = saves.getContent();
        Map<Long, ItemQuestionSummaryResponse> items = byId(
                itemService.getPublicQuestions(targetIds(rows, SaveTargetContent.ITEM_QUESTION)),
                ItemQuestionSummaryResponse::id);
        Map<Long, RatingContentSummaryResponse> ratings = byId(
                ratingService.getPublicContents(targetIds(rows, SaveTargetContent.RATING_CONTENT)),
                RatingContentSummaryResponse::id);
        List<Long> memeIds = targetIds(rows, SaveTargetContent.MEME);
        Map<Long, MemeCardResponse> memes = memeIds.isEmpty() ? Map.of()
                : byId(memeService.getVisibleMemes(memeIds), MemeCardResponse::id);

        return PageResponse.from(saves, save -> {
            SavedContentResponse response = SavedContentResponse.from(save);
            return switch (save.getTargetContent()) {
                case ITEM_QUESTION -> response.withItem(items.get(save.getTargetId()));
                case RATING_CONTENT -> response.withRating(ratings.get(save.getTargetId()));
                case MEME -> response.withMeme(memes.get(save.getTargetId()));
            };
        });
    }

    @Override
    public SavedCount countMine(Long userId) {
        return new SavedCount(saveRepository.countByUserId(userId));
    }

    @Override
    @Transactional
    public void deleteAllOf(Long userId) {
        saveRepository.deleteByUserId(userId);
    }

    /** 일반 화면에서 볼 수 있는 글인지. 각 도메인의 공개 기준을 따른다(밈은 경고 걸린 문서도 볼 수 있다) */
    private boolean isVisible(SaveTargetContent content, Long targetId) {
        List<Long> ids = List.of(targetId);
        return switch (content) {
            case ITEM_QUESTION -> !itemService.getPublicQuestions(ids).isEmpty();
            case RATING_CONTENT -> !ratingService.getPublicContents(ids).isEmpty();
            case MEME -> !memeService.getVisibleMemes(ids).isEmpty();
        };
    }

    private static List<Long> targetIds(List<Save> saves, SaveTargetContent content) {
        return saves.stream()
                .filter(save -> save.getTargetContent() == content)
                .map(Save::getTargetId)
                .distinct()
                .toList();
    }

    private static <T> Map<Long, T> byId(List<T> values, Function<T, Long> id) {
        return values.stream().collect(Collectors.toMap(id, Function.identity(), (first, second) -> first));
    }
}
