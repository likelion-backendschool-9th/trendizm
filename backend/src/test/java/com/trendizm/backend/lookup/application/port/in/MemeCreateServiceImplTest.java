package com.trendizm.backend.lookup.application.port.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.out.external.MemeSourceLock;
import com.trendizm.backend.lookup.application.port.out.external.WebRedirectClient;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** 잠금을 못 잡는 상황과 푸는 순서는 통합 테스트로 만들기 어려워서, 잠금과 쓰기 서비스를 mock으로 바꿔 확인한다 */
class MemeCreateServiceImplTest {

    private static final String URL = "https://example.com/1";

    private final MemeInterpretationService interpretationService = mock(MemeInterpretationService.class);
    private final WebRedirectClient webRedirectClient = mock(WebRedirectClient.class);
    private final MemeSourceLock sourceLock = mock(MemeSourceLock.class);
    private final MemeCreateServiceImpl service =
            new MemeCreateServiceImpl(interpretationService, webRedirectClient, sourceLock);

    private static CreateMemeInterpretationCommand command(String sourceUrl) {
        return new CreateMemeInterpretationCommand("알잘딱깔센", 2L, "뜻", "내용", sourceUrl, null);
    }

    @Test
    @DisplayName("다른 요청이 같은 단어·출처 잠금을 놓지 않으면 기다리다가 409 MEME_SOURCE_BUSY이고, 의견을 쓰지 않는다")
    void 잠금_못_잡음() {
        given(sourceLock.acquire(anyString(), anyString(), any(Duration.class))).willReturn(false);

        long start = System.nanoTime();
        assertThatThrownBy(() -> service.createInterpretation(command(URL)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_SOURCE_BUSY);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(MemeCreateServiceImpl.SOURCE_LOCK_WAIT);
        verifyNoInteractions(interpretationService);
        verify(sourceLock, never()).release(anyString(), anyString());
    }

    @Test
    @DisplayName("잠금은 쓰기(트랜잭션)가 돌아온 뒤 푼다. 쓰기가 실패해도 푼다")
    void 잠금은_쓰기_뒤에_풀기() {
        given(sourceLock.acquire(anyString(), anyString(), any(Duration.class))).willReturn(true);
        given(interpretationService.createInterpretation(command(URL))).willThrow(new IllegalStateException("쓰기 실패"));
        given(webRedirectClient.redirectLocation(URL)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.createInterpretation(command(URL))).isInstanceOf(IllegalStateException.class);

        String key = MemeCreateServiceImpl.sourceKey("알잘딱깔센", URL);
        InOrder order = inOrder(sourceLock, interpretationService);
        order.verify(sourceLock).acquire(eq(key), anyString(), eq(MemeCreateServiceImpl.SOURCE_LOCK_TTL));
        order.verify(interpretationService).createInterpretation(command(URL));
        order.verify(sourceLock).release(eq(key), anyString());
    }

    @Test
    @DisplayName("저장 뒤 잠금을 풀다 Redis가 끊겨도 저장 결과를 그대로 준다(500이면 다시 눌러 의견이 두 번 등록된다)")
    void 잠금_풀기_실패해도_성공() {
        LookupInterpretationsResponse saved = mock(LookupInterpretationsResponse.class);
        given(sourceLock.acquire(anyString(), anyString(), any(Duration.class))).willReturn(true);
        given(webRedirectClient.redirectLocation(URL)).willReturn(Optional.empty());
        given(interpretationService.createInterpretation(command(URL))).willReturn(saved);
        willThrow(new IllegalStateException("Redis 끊김")).given(sourceLock).release(anyString(), anyString());

        assertThat(service.createInterpretation(command(URL))).isSameAs(saved);
    }

    @Test
    @DisplayName("잠금 키는 같은 글이면 주소 모양이 달라도 같고, 단어·글이 다르면 다르다. 일반 주소는 정규화한 주소로 짓는다")
    void 잠금_키() {
        String desktop = "https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189";
        String mobile = "https://m.dcinside.com/board/neologism/189";

        assertThat(MemeCreateServiceImpl.sourceKey("tmi", desktop))
                .isEqualTo(MemeCreateServiceImpl.sourceKey("tmi", mobile))
                .isNotEqualTo(MemeCreateServiceImpl.sourceKey("tmi", "https://m.dcinside.com/board/neologism/190"))
                .isNotEqualTo(MemeCreateServiceImpl.sourceKey("밈", mobile))
                .hasSize(64);
        // 글 id가 사이트 전체에서 하나인 곳은 게시판이 달라도(짧은 주소) 같은 키다
        assertThat(MemeCreateServiceImpl.sourceKey("tmi", "https://www.fmkorea.com/best/10707897812"))
                .isEqualTo(MemeCreateServiceImpl.sourceKey("tmi", "https://www.fmkorea.com/10707897812"));
        assertThat(MemeCreateServiceImpl.sourceKey("tmi", "https://www.instagram.com/p/abc/?igsh=x"))
                .isEqualTo(MemeCreateServiceImpl.sourceKey("tmi", "https://instagram.com/p/abc"));
    }

    @Test
    @DisplayName("영상·SNS 사이트(하위 도메인 포함) 주소는 리다이렉트를 확인하지 않는다. 비슷한 이름의 다른 도메인은 확인한다")
    void 알려진_사이트는_리다이렉트_확인_안_함() {
        given(sourceLock.acquire(anyString(), anyString(), any(Duration.class))).willReturn(true);

        service.createInterpretation(command("https://www.youtube.com/watch?v=abc"));
        service.createInterpretation(command("https://youtu.be/abc"));
        service.createInterpretation(command("https://M.YouTube.com/shorts/abc"));

        verifyNoInteractions(webRedirectClient);
        assertThat(MemeCreateServiceImpl.isKnownSite("https://notyoutube.com/watch?v=abc")).isFalse();
        assertThat(MemeCreateServiceImpl.isKnownSite("https://youtube.com.example.com/x")).isFalse();
        assertThat(MemeCreateServiceImpl.isKnownSite("https://x.com/a/status/1")).isTrue();
        assertThat(MemeCreateServiceImpl.isKnownSite("not a url")).isFalse();
    }
}
