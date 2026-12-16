package com.trendizm.backend.item.adapter.in.web;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.adapter.in.web.dto.CreateItemCommentRequest;
import com.trendizm.backend.item.adapter.in.web.dto.CreateItemQuestionRequest;
import com.trendizm.backend.item.adapter.in.web.dto.CreateItemRequest;
import com.trendizm.backend.item.adapter.in.web.dto.UpdateItemCommentRequest;
import com.trendizm.backend.item.application.dto.ItemAdjacentResponse;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemResponse;
import com.trendizm.backend.item.application.dto.ItemsBlocksResponse;
import com.trendizm.backend.item.application.dto.ItemsCommentResponse;
import com.trendizm.backend.item.application.dto.ItemsRecommendationUnlockResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.ItemsUnlockedMeResponse;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemCommentSort;
import com.trendizm.backend.item.application.port.ItemQuestionSort;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemCategory;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 트렌드 아이템 API. 경로의 itemId는 질문 글 id다.
 * 조회(GET)는 로그인 없이, 쓰기(POST·DELETE)는 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig).
 */
@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {

    /**
     * 로그인하지 않고 공개 API를 부르면 principal이 "anonymousUser" 문자열이라 expression = "id"가 실패한다.
     * 그래서 조회 API는 이 식으로 로그인하지 않았을 때 null을 받는다.
     */
    private static final String OPTIONAL_USER_ID = "#this == 'anonymousUser' ? null : id";

    private final ItemService itemService;

    /**
     * 질문 글 목록. 로그인했으면 내가 차단한 회원의 글은 빠진다.
     * category·subcategory는 slug 값(예: fashion, eyewear-accessories)이고
     * 보내지 않거나 빈 값(?category=)이면 전체다.
     * 없는 slug면 ITEM_INVALID_CATEGORY.
     * sort는 latest(기본, 최신순)·oldest·recommendations·likes.
     * 파라미터를 빼면 최신순이고, 빈 값·없는 slug면 ITEM_INVALID_SORT
     */
    @GetMapping
    public PageResponse<ItemsResponse> getQuestions(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String subcategory,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        ItemCategory parsedCategory = isBlank(category) ? null : ItemCategory.fromSlug(category.strip())
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_CATEGORY));
        ItemSubcategory parsedSubcategory = isBlank(subcategory) ? null : ItemSubcategory.fromSlug(subcategory.strip())
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_CATEGORY));
        ItemQuestionSort parsedSort = sort == null
                ? ItemQuestionSort.LATEST
                : ItemQuestionSort.fromSlug(sort.strip())
                        .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_SORT));
        return itemService.getQuestions(
                new ItemQuestionQuery(parsedCategory, parsedSubcategory, page, size, viewerId, parsedSort));
    }

    /**
     * 내가 연 추천 아이템(마이페이지 열어본 아이템). 최근에 연 것부터. 예: GET /api/items/unlocked/me?page=0&size=10
     * 조회(GET)라 로그인 없이도 여기까지 오지만, 보는 사람을 알 수 없으면 401로 응답한다
     */
    @GetMapping("/unlocked/me")
    public PageResponse<ItemsUnlockedMeResponse> getMyUnlocks(
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 50, message = "size는 50 이하여야 합니다.") int size,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long userId) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return itemService.getMyUnlocks(userId, page, size);
    }

    /** 이전/다음 글 (공개 글 기준). 예: { "previous": { "id": 2, "title": "..." }, "next": null } */
    @GetMapping("/{itemId}/adjacent")
    public ItemAdjacentResponse getAdjacentQuestions(@PathVariable Long itemId) {
        return itemService.getAdjacentQuestions(itemId);
    }

    /** 질문 글 상세. 조회수(viewCount)가 1 오른다. 로그인한 회원은 글마다 24시간에 한 번만 센다 */
    @GetMapping("/{itemId}")
    public ItemResponse getQuestion(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return itemService.getQuestion(itemId, viewerId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItemsResponse.Create createQuestion(
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemQuestionRequest request) {
        return itemService.createQuestion(request.toCommand(userId));
    }

    /**
     * 댓글 목록. sort는 latest(기본, 최신순)·likes(공감 많은 순). 없는 값이면 ITEM_INVALID_SORT
     * 댓글마다 대댓글(replies)이 오래된 순으로 들어 있고, page·size는 댓글 기준이다
     */
    @GetMapping("/{itemId}/comments")
    public PageResponse<ItemCommentsResponse> getComments(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        ItemCommentSort parsedSort = ItemCommentSort.fromSlug(sort.strip())
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_SORT));
        return itemService.getComments(itemId, viewerId, parsedSort, page, size);
    }

    @PostMapping("/{itemId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemCommentsResponse createComment(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemCommentRequest request) {
        return itemService.createComment(request.toCommand(itemId, userId));
    }

    /** 내 댓글 수정(내용만) */
    @PatchMapping("/comments/{commentId}")
    public ItemsCommentResponse updateComment(
            @PathVariable Long commentId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody UpdateItemCommentRequest request) {
        return itemService.updateComment(request.toCommand(commentId, userId));
    }

    /** 내 댓글 삭제. 대댓글이 남아 있으면 "삭제된 댓글"로 흔적만 남는다 */
    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long commentId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.deleteComment(commentId, userId);
    }

    /** 질문 글 "좋아요". 내 글은 누를 수 없다(400) */
    @PostMapping("/{itemId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void likeQuestion(@PathVariable Long itemId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.likeQuestion(itemId, userId);
    }

    @DeleteMapping("/{itemId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlikeQuestion(@PathVariable Long itemId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.unlikeQuestion(itemId, userId);
    }

    /** 질문 글 작성자를 차단한다(트렌드 아이템 안에서만). 내 글이면 400 */
    @PostMapping("/{itemId}/block-author")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void blockQuestionAuthor(@PathVariable Long itemId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.blockQuestionAuthor(itemId, userId);
    }

    @PostMapping("/comments/{commentId}/block-author")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void blockCommentAuthor(@PathVariable Long commentId,
                                   @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.blockCommentAuthor(commentId, userId);
    }

    @PostMapping("/recommendations/{recommendationId}/block-author")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void blockRecommendationAuthor(@PathVariable Long recommendationId,
                                          @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.blockRecommendationAuthor(recommendationId, userId);
    }

    /**
     * 내가 차단한 회원 목록(최근 것부터). 예: [{ "id": 3, "nickname": "닉네임", "blockedAt": "..." }]
     * 조회(GET)라 로그인 없이도 여기까지 오지만, 보는 사람을 알 수 없으면 401로 응답한다
     */
    @GetMapping("/blocks")
    public List<ItemsBlocksResponse> getBlocks(@AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long userId) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return itemService.getBlocks(userId);
    }

    /** 차단 해제. id는 목록의 차단 번호다. 없거나 남의 차단이면 404 */
    @DeleteMapping("/blocks/{blockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@PathVariable Long blockId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.unblock(blockId, userId);
    }

    /** 질문자가 해결됐다고 표시한다. 질문자가 아니면 403 */
    @PostMapping("/{itemId}/solved")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markSolved(@PathVariable Long itemId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.changeSolved(itemId, userId, true);
    }

    /** 해결 표시를 푼다. 질문자가 아니면 403 */
    @DeleteMapping("/{itemId}/solved")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unmarkSolved(@PathVariable Long itemId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.changeSolved(itemId, userId, false);
    }

    @PostMapping("/comments/{commentId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void likeComment(@PathVariable Long commentId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.likeComment(commentId, userId);
    }

    @DeleteMapping("/comments/{commentId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlikeComment(@PathVariable Long commentId, @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.unlikeComment(commentId, userId);
    }

    /** 추천 아이템 목록 ("추천해요" 많은 순). 잠긴 아이템은 이름·판매처·설명·이미지·링크가 null이다 */
    @GetMapping("/{itemId}/recommendations")
    public List<ItemRecommendationsResponse> getRecommendations(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return itemService.getRecommendations(itemId, viewerId);
    }

    @PostMapping("/{itemId}/recommendations")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemRecommendationsResponse createRecommendation(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemRequest request) {
        return itemService.createRecommendation(request.toCommand(itemId, userId));
    }

    /** 화면에서 "전체"를 고르면 ?category= 처럼 빈 값이 올 수 있어서, 보내지 않은 것과 같게 본다 */
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 추천 아이템 잠금 해제 (100P). 열린 아이템(이름·판매처·가격·태그·설명·이미지·링크 포함)을 돌려준다.
     * 이미 열람했거나 내가 등록한 아이템이면 포인트를 쓰지 않는다. 포인트가 부족하면 409 INSUFFICIENT_POINT_BALANCE
     */
    @PostMapping("/recommendations/{recommendationId}/unlock")
    public ItemsRecommendationUnlockResponse unlockRecommendation(
            @PathVariable Long recommendationId,
            @AuthenticationPrincipal(expression = "id") Long userId) {
        return itemService.unlockRecommendation(recommendationId, userId);
    }

    /** "추천해요". 열어 본 아이템만 누를 수 있고(아니면 403 ITEM_LIKE_NOT_UNLOCKED), 내 아이템은 누를 수 없다(400 ITEM_LIKE_OWN_ITEM) */
    @PostMapping("/recommendations/{recommendationId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void likeRecommendation(@PathVariable Long recommendationId,
                                   @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.likeRecommendation(recommendationId, userId);
    }

    @DeleteMapping("/recommendations/{recommendationId}/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlikeRecommendation(@PathVariable Long recommendationId,
                                     @AuthenticationPrincipal(expression = "id") Long userId) {
        itemService.unlikeRecommendation(recommendationId, userId);
    }
}
