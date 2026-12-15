package com.trendizm.backend.item.adapter.in.web;

import com.trendizm.backend.accuse.application.dto.ItemAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsRecommendationAccusesResponse;
import com.trendizm.backend.item.adapter.in.web.dto.CreateItemAccuseRequest;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 트렌드 아이템 질문 글·추천 아이템·댓글 신고 API. 쓰기 요청이라 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig).
 * 요청 형식은 셋 다 같다(CreateItemAccuseRequest). 한 사람은 같은 대상을 한 번만 신고할 수 있고, 자기가 쓴 글은 신고할 수 없다.
 * 추천 아이템은 잠금 해제한 회원만 신고할 수 있다.
 */
@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemAccuseController {

    private final ItemAccuseService itemAccuseService;

    @PostMapping("/{itemId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemAccusesResponse accuseQuestion(
            @PathVariable Long itemId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemAccuseRequest request) {
        return itemAccuseService.accuseQuestion(request.toCommand(itemId, userId));
    }

    @PostMapping("/recommendations/{recommendationId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemsRecommendationAccusesResponse accuseRecommendation(
            @PathVariable Long recommendationId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemAccuseRequest request) {
        return itemAccuseService.accuseRecommendation(request.toCommand(recommendationId, userId));
    }

    /** 댓글과 대댓글 모두 이 경로로 신고한다 */
    @PostMapping("/comments/{commentId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemsCommentAccusesResponse accuseComment(
            @PathVariable Long commentId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateItemAccuseRequest request) {
        return itemAccuseService.accuseComment(request.toCommand(commentId, userId));
    }
}
