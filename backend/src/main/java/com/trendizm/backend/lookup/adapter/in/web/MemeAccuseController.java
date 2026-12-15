package com.trendizm.backend.lookup.adapter.in.web;

import com.trendizm.backend.accuse.application.dto.LookupCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupInterpretationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.lookup.adapter.in.web.dto.CreateMemeAccuseRequest;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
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
 * 밈 문서·의견·댓글 신고 API. 쓰기 요청이라 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig).
 * 요청 형식은 셋 다 같다(CreateMemeAccuseRequest). 한 사람은 같은 대상을 한 번만 신고할 수 있고, 자기가 쓴 글은 신고할 수 없다.
 * 문서는 처음 만든 회원, 의견·댓글은 작성자가 자기 글이다.
 */
@RestController
@RequestMapping("/api/lookup")
@RequiredArgsConstructor
public class MemeAccuseController {

    private final MemeAccuseService memeAccuseService;

    @PostMapping("/memes/{memeId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public LookupMemeAccusesResponse accuseMeme(
            @PathVariable Long memeId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateMemeAccuseRequest request) {
        return memeAccuseService.accuseMeme(request.toCommand(memeId, userId));
    }

    @PostMapping("/interpretations/{interpretationId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public LookupInterpretationAccusesResponse accuseInterpretation(
            @PathVariable Long interpretationId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateMemeAccuseRequest request) {
        return memeAccuseService.accuseInterpretation(request.toCommand(interpretationId, userId));
    }

    /** 댓글과 대댓글 모두 이 경로로 신고한다 */
    @PostMapping("/comments/{commentId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public LookupCommentAccusesResponse accuseComment(
            @PathVariable Long commentId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateMemeAccuseRequest request) {
        return memeAccuseService.accuseComment(request.toCommand(commentId, userId));
    }
}
