package com.trendizm.backend.save.adapter.in.web;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.save.application.dto.ItemSavedResponse;
import com.trendizm.backend.save.application.dto.LookupMemeSavedResponse;
import com.trendizm.backend.save.application.dto.RatingSavedResponse;
import com.trendizm.backend.save.application.dto.SavesMeCountResponse;
import com.trendizm.backend.save.application.dto.command.SavedContentQuery;
import com.trendizm.backend.save.application.dto.SavesMeResponse;
import com.trendizm.backend.save.application.exception.SaveErrorCode;
import com.trendizm.backend.save.application.port.SaveService;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 저장(찜) API(#229). 저장 여부·저장·해제는 각 콘텐츠 주소 아래 /saved에 둔다.
 * - 트렌드 아이템 질문 글: /api/items/{itemId}/saved
 * - 호불호 평점 콘텐츠: /api/ratings/{ratingId}/saved
 * - 밈 문서: /api/lookup/memes/{memeId}/saved
 * GET은 공개 경로라 로그인하지 않아도 부를 수 있고 그때는 false다. PUT(저장)·DELETE(해제)는 로그인이 필요하다.
 * 세 가지 모두 { saved } 를 돌려준다. 내 저장 목록은 /api/saves/me, 저장한 수는 /api/saves/me/count (둘 다 로그인 필요)
 */
@RestController
@RequiredArgsConstructor
public class SaveController {

    /**
     * 로그인하지 않고 공개 API를 부르면 principal이 "anonymousUser" 문자열이라 expression = "id"가 실패한다.
     * 그래서 저장 여부 조회는 이 식으로 로그인하지 않았을 때 null을 받는다.
     */
    private static final String OPTIONAL_USER_ID = "#this == 'anonymousUser' ? null : id";

    private static final String ITEM = "/api/items/{targetId}/saved";
    private static final String RATING = "/api/ratings/{targetId}/saved";
    private static final String MEME = "/api/lookup/memes/{targetId}/saved";

    private final SaveService saveService;

    @GetMapping(ITEM)
    public ItemSavedResponse getItemStatus(@PathVariable Long targetId,
                                           @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return saveService.getItemStatus(viewerId, targetId);
    }

    @PutMapping(ITEM)
    public ItemSavedResponse saveItem(@PathVariable Long targetId,
                                      @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.saveItem(userId, targetId);
    }

    @DeleteMapping(ITEM)
    public ItemSavedResponse unsaveItem(@PathVariable Long targetId,
                                        @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.unsaveItem(userId, targetId);
    }

    @GetMapping(RATING)
    public RatingSavedResponse getRatingStatus(@PathVariable Long targetId,
                                               @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return saveService.getRatingStatus(viewerId, targetId);
    }

    @PutMapping(RATING)
    public RatingSavedResponse saveRating(@PathVariable Long targetId,
                                          @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.saveRating(userId, targetId);
    }

    @DeleteMapping(RATING)
    public RatingSavedResponse unsaveRating(@PathVariable Long targetId,
                                            @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.unsaveRating(userId, targetId);
    }

    @GetMapping(MEME)
    public LookupMemeSavedResponse getMemeStatus(@PathVariable Long targetId,
                                                 @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return saveService.getMemeStatus(viewerId, targetId);
    }

    @PutMapping(MEME)
    public LookupMemeSavedResponse saveMeme(@PathVariable Long targetId,
                                            @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.saveMeme(userId, targetId);
    }

    @DeleteMapping(MEME)
    public LookupMemeSavedResponse unsaveMeme(@PathVariable Long targetId,
                                              @AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.unsaveMeme(userId, targetId);
    }

    /**
     * 내 저장 목록 (최근 저장한 순). type은 item·rating·meme이고, 보내지 않거나 빈 값(?type=)이면 전체다.
     * 없는 값이면 SAVE_INVALID_TYPE. 숨겨졌거나 지워진 대상은 available = false로 온다.
     * 예: GET /api/saves/me?type=item&page=0&size=10
     */
    @GetMapping("/api/saves/me")
    public PageResponse<SavesMeResponse> getMySaves(
            @AuthenticationPrincipal(expression = "id") Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 50, message = "size는 50 이하여야 합니다.") int size) {
        SaveTargetContent parsedType = type == null || type.isBlank() ? null
                : SaveTargetContent.fromSlug(type.strip())
                        .orElseThrow(() -> new BusinessException(SaveErrorCode.SAVE_INVALID_TYPE));
        return saveService.getMySaves(new SavedContentQuery(userId, parsedType, page, size));
    }

    /** 내가 저장한 수(숨겨지거나 지워진 대상 포함). 예: GET /api/saves/me/count → { "count": 5 } */
    @GetMapping("/api/saves/me/count")
    public SavesMeCountResponse countMySaves(@AuthenticationPrincipal(expression = "id") Long userId) {
        return saveService.countMine(userId);
    }
}
