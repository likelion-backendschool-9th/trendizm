package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeCreateService;
import com.trendizm.backend.lookup.application.event.MemeCreatedEvent;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.WebRedirectClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.support.InMemoryMemeSourceLock;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 의견 쓰기의 입구(MemeCreateService)와 같은 단어·출처 잠금. DB 제약 없이 서비스가 중복을 막는지 본다.
 * 스레드마다 트랜잭션이 커밋되어야 하고, 입구가 트랜잭션 밖(NOT_SUPPORTED)에서 실행되어 @Transactional을 붙이지 않는다.
 * 테스트가 끝나면 테이블을 비운다. 리다이렉트 주소 읽기(외부 접속)는 mock으로 바꾼다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM meme_interpretations", "DELETE FROM memes", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemeCreateConcurrencyTest {

    /** 먼저 쓴 요청이 잠금을 쥔 채 커밋을 미루는 시간. 다른 요청이 그 사이 들어와 잠금을 기다리게 된다 */
    private static final long HOLD_MILLIS = 300;

    private static final String DESKTOP = "https://gall.dcinside.com/mgallery/board/view/?id=neologism&no=189";
    private static final String MOBILE = "https://m.dcinside.com/board/neologism/189";

    @Autowired private MemeCreateService createService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemberService memberService;
    @Autowired private SlowCommit slowCommit;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private InMemoryMemeSourceLock sourceLock;

    @MockitoBean
    private WebRedirectClient webRedirectClient;

    private Long first;
    private Long second;

    @BeforeEach
    void setUp() {
        first = memberService.register(new RegisterMemberCommand("first@test.com", "encoded", "먼저", false));
        second = memberService.register(new RegisterMemberCommand("second@test.com", "encoded", "나중", false));
    }

    private static CreateMemeInterpretationCommand command(Long userId, String sourceUrl) {
        return new CreateMemeInterpretationCommand("킹받네", userId, "뜻", "내용", sourceUrl, null);
    }

    @Test
    @DisplayName("같은 글을 다른 주소 모양으로 동시에 쓰면, 나중 요청은 먼저 요청의 커밋을 기다렸다가 같은 문서에 의견을 붙인다")
    void 동시_작성() throws Exception {
        // 먼저 요청은 문서를 저장한 뒤 커밋 전에 HOLD_MILLIS만큼 멈춘다(SlowCommit). 잠금이 없으면 나중 요청이 그 사이
        // 커밋 안 된 문서를 못 보고 하나 더 만든다
        slowCommit.arm();
        CompletableFuture<LookupInterpretationsResponse> writing =
                CompletableFuture.supplyAsync(() -> createService.createInterpretation(command(first, DESKTOP)));
        assertThat(slowCommit.saved.await(10, TimeUnit.SECONDS)).isTrue();

        LookupInterpretationsResponse later = createService.createInterpretation(command(second, MOBILE));

        assertThat(later.memeId()).isEqualTo(writing.get(10, TimeUnit.SECONDS).memeId());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM memes", Long.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM meme_interpretations", Long.class)).isEqualTo(2);
        assertThat(sourceLock.size()).isZero();
    }

    @Test
    @DisplayName("규칙으로 나눌 수 있는 주소는 리다이렉트를 확인하지 않는다")
    void 나눌_수_있는_주소() {
        createService.createInterpretation(command(first, MOBILE));

        verify(webRedirectClient, never()).redirectLocation(anyString());
    }

    @Test
    @DisplayName("모르는 모양의 주소는 한 번 요청해, Location이 커뮤니티 글 주소면 그 글로 저장한다")
    void 리다이렉트_주소로_저장() {
        given(webRedirectClient.redirectLocation("https://dc.example/s/abc")).willReturn(Optional.of(DESKTOP));

        Long memeId = createService.createInterpretation(command(first, "https://dc.example/s/abc")).memeId();

        Meme meme = memeRepository.findById(memeId).orElseThrow();
        assertThat(meme.getSourceSite()).isEqualTo(SourceSite.DCINSIDE);
        assertThat(meme.getSourcePostId()).isEqualTo("189");
        assertThat(jdbcTemplate.queryForObject("SELECT source_url FROM memes WHERE id = ?", String.class, memeId)).isNull();
    }

    @Test
    @DisplayName("Location이 없거나 커뮤니티 글 주소가 아니면(로그인 페이지 등) 받은 주소를 그대로 정규화해 저장한다")
    void 리다이렉트_주소_안_씀() {
        given(webRedirectClient.redirectLocation("https://www.instagram.com/p/abc/"))
                .willReturn(Optional.of("https://www.instagram.com/accounts/login/"));
        given(webRedirectClient.redirectLocation("https://example.com/post/1")).willReturn(Optional.empty());

        Long instagram = createService.createInterpretation(command(first, "https://www.instagram.com/p/abc/")).memeId();
        Long example = createService.createInterpretation(command(first, "https://example.com/post/1")).memeId();

        assertThat(memeRepository.findById(instagram).orElseThrow().getSourceUrl()).isEqualTo("https://instagram.com/p/abc");
        assertThat(memeRepository.findById(example).orElseThrow().getSourceUrl()).isEqualTo("https://example.com/post/1");
    }

    /**
     * 문서를 만든 트랜잭션 안(커밋 전)에서 MemeCreatedEvent를 받아, 켜 둔 한 번만 HOLD_MILLIS 멈춘다.
     * @EventListener는 발행한 스레드·트랜잭션에서 바로 실행되어 그동안 커밋이 미뤄진다
     */
    static class SlowCommit {
        private final AtomicBoolean armed = new AtomicBoolean();
        final CountDownLatch saved = new CountDownLatch(1);

        void arm() {
            armed.set(true);
        }

        @EventListener
        void onCreated(MemeCreatedEvent event) throws InterruptedException {
            if (armed.compareAndSet(true, false)) {
                saved.countDown();
                Thread.sleep(HOLD_MILLIS);
            }
        }
    }

    @TestConfiguration
    static class SlowCommitConfig {
        @Bean
        SlowCommit slowCommit() {
            return new SlowCommit();
        }
    }
}
