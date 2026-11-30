package com.trendizm.backend.lookup.adapter.in.web;

import com.trendizm.backend.lookup.adapter.in.web.dto.ChangeVisibilityRequest;
import com.trendizm.backend.lookup.adapter.in.web.dto.ChangeWordStatusRequest;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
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
 * 밈 단어·문서·의견·댓글 관리 (관리자). /api/admin/**은 ADMIN만 쓸 수 있다 (auth/adapter/out/security/SecurityConfig).
 * 처리하면 그 대상의 처리 대기 신고가 닫힌다. 관리자 대시보드(12.x)를 만들 때 admin 패키지로 옮길 수 있다.
 */
@RestController
@RequestMapping("/api/admin/lookup")
@RequiredArgsConstructor
public class MemeAdminController {

    private final MemeModerationService moderationService;

    /** 댓글·대댓글 삭제. 화면에는 "삭제된 댓글"로 남는다 */
    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long commentId) {
        moderationService.deleteComment(commentId);
    }

    /** 의견 숨기기·숨김 해제. 예: PUT /api/admin/lookup/interpretations/3/visibility { "hidden": true } */
    @PutMapping("/interpretations/{interpretationId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeInterpretationVisibility(@PathVariable Long interpretationId,
                                               @Valid @RequestBody ChangeVisibilityRequest request) {
        moderationService.changeInterpretationVisibility(interpretationId, request.hidden());
    }

    /** 단어 경고 걸기·풀기. 예: PUT /api/admin/lookup/words/status { "word": "알잘딱깔센", "status": "warned" } */
    @PutMapping("/words/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeWordStatus(@Valid @RequestBody ChangeWordStatusRequest request) {
        moderationService.changeWordStatus(request.word(), request.status());
    }

    /** 문서 하나 숨기기·숨김 해제. 예: PUT /api/admin/lookup/memes/3/visibility { "hidden": true } */
    @PutMapping("/memes/{memeId}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMemeVisibility(@PathVariable Long memeId, @Valid @RequestBody ChangeVisibilityRequest request) {
        moderationService.changeMemeVisibility(memeId, request.hidden());
    }
}
