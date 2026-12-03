package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.ChangeAdminAdRequest;
import com.trendizm.backend.admin.adapter.in.web.dto.ChangeVisibilityRequest;
import com.trendizm.backend.admin.adapter.in.web.dto.ChangeWarningRequest;
import com.trendizm.backend.admin.adapter.in.web.dto.DeleteCommentRequest;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자의 대상 처리(숨김·경고·삭제·광고 표시). /api/admin/**은 ADMIN만 쓸 수 있다.
 * 처리하면 그 대상의 처리 대기 신고가 닫힌다. type은 신고 내역과 같은 slug다.
 */
@RestController
@RequestMapping("/api/admin/moderation")
@RequiredArgsConstructor
public class AdminModerationController {

    private final AdminModerationService moderationService;

    /**
     * 숨기기·숨김 해제. 밈 문서(memes)·의견(meme-interpretations), 질문 글(item-questions), 추천 아이템(item-recommendations),
     * 평점 후기(rating-reviews)만 된다.
     * 예: PUT /api/admin/moderation/memes/3/visibility { "hidden": true, "reason": "hate" }
     */
    @PutMapping("/{type}/{targetId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeVisibility(@PathVariable String type, @PathVariable Long targetId,
                                 @Valid @RequestBody ChangeVisibilityRequest request) {
        moderationService.changeVisibility(type, targetId, request.hidden(), request.reason());
    }

    /** 밈 문서의 단어에 경고 걸기·풀기. 예: PUT /api/admin/moderation/memes/3/warning { "warned": true } */
    @PutMapping("/memes/{memeId}/warning")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeWarning(@PathVariable Long memeId, @Valid @RequestBody ChangeWarningRequest request) {
        moderationService.changeWarning(memeId, request.warned());
    }

    /**
     * 댓글 삭제. 밈 댓글(meme-comments)·아이템 댓글(item-comments)만 된다. 화면에는 "삭제된 댓글"로 남는다.
     * 예: DELETE /api/admin/moderation/meme-comments/9 { "reason": "hate" }
     */
    @DeleteMapping("/{type}/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable String type, @PathVariable Long commentId,
                              @Valid @RequestBody DeleteCommentRequest request) {
        moderationService.deleteComment(type, commentId, request.reason());
    }

    /** 추천 아이템 광고 표시·해제. 예: PUT /api/admin/moderation/item-recommendations/5/ad { "marked": true } */
    @PutMapping("/item-recommendations/{itemId}/ad")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeAdminAd(@PathVariable Long itemId, @Valid @RequestBody ChangeAdminAdRequest request) {
        moderationService.changeAdminAd(itemId, request.marked());
    }
}
