package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeCreateService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.out.external.MemeSourceLock;
import com.trendizm.backend.lookup.application.port.out.external.WebRedirectClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 의견 쓰기의 입구. 출처 주소를 정리하고 같은 단어·출처 잠금을 잡은 뒤 의견을 쓴다.
 * - 외부 접속과 잠금 대기 중에 DB 연결을 잡고 있지 않게 NOT_SUPPORTED로 실행한다. 쓰기는 MemeInterpretationService(인 포트)를
 *   거쳐 그쪽 트랜잭션에서 한다. 같은 클래스 안에서 부르면 프록시를 거치지 않아 트랜잭션이 열리지 않으므로 빈을 나눴다.
 * - 잠금은 그 호출이 돌아온 뒤(= 커밋 뒤) 푼다. 커밋 전에 풀면 다음 요청이 아직 보이지 않는 문서를 "없음"으로 보고 하나 더 만든다.
 * - 사이트마다 따로 규칙을 두지 않고, 모르는 모양의 주소는 서버가 옮겨 주는 주소(Location)로 다시 나눠 본다(#341).
 *   Location은 커뮤니티 글 주소(SourcePost.parse)일 때만 쓴다. 로그인 페이지처럼 다른 곳으로 보내는 주소는 출처로 저장하지 않는다.
 *   정규화 규칙이 이미 있는 영상·SNS 사이트(MemeSite)는 확인하지 않는다. 커뮤니티 글로 옮겨 가지 않는데 등록만 느려진다.
 * - 링크로 찾기(GET, 로그인 없음)는 외부에 접속하지 않는다. 누구나 서버가 외부에 요청하게 만들 수 있어서다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeCreateServiceImpl implements MemeCreateService {

    /**
     * 같은 단어·출처 잠금이 저절로 풀리는 시간. DB 연결을 기다리는 시간(Hikari 기본 최대 30초)과 저장 시간을 더한 것보다 길게 둔다.
     * 짧으면 DB가 붐빌 때 첫 요청이 저장하기 전에 잠금이 풀려 다음 요청이 같은 문서를 또 만든다.
     * 평소에는 저장 직후 바로 풀리므로 느려지지 않는다. 저장 도중 서버가 죽으면 그 단어·출처만 최대 이만큼 등록할 수 없다(MEME_SOURCE_BUSY)
     */
    static final Duration SOURCE_LOCK_TTL = Duration.ofSeconds(60);

    /** 다른 요청이 같은 단어·출처 잠금을 잡고 있을 때 기다리는 최대 시간. 넘으면 잠시 뒤 다시 하라고 알린다 */
    static final Duration SOURCE_LOCK_WAIT = Duration.ofSeconds(3);

    private static final Duration SOURCE_LOCK_RETRY = Duration.ofMillis(50);

    private final MemeInterpretationService interpretationService;
    private final WebRedirectClient webRedirectClient;
    private final MemeSourceLock sourceLock;

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LookupInterpretationsResponse createInterpretation(CreateMemeInterpretationCommand command) {
        CreateMemeInterpretationCommand resolved = resolveSource(command);
        String key = sourceKey(Meme.normalizeWord(resolved.word()), resolved.sourceUrl());
        String token = acquire(key);
        try {
            return interpretationService.createInterpretation(resolved);
        } finally {
            release(key, token);
        }
    }

    private CreateMemeInterpretationCommand resolveSource(CreateMemeInterpretationCommand command) {
        if (SourcePost.parse(command.sourceUrl()).isPresent() || isKnownSite(command.sourceUrl())) {
            return command;
        }
        return webRedirectClient.redirectLocation(command.sourceUrl().strip())
                .filter(location -> SourcePost.parse(location).isPresent())
                .map(command::withSourceUrl)
                .orElse(command);
    }

    /** MemeSite의 도메인이거나 그 하위 도메인. 주소로 읽을 수 없으면 false(확인해 본다) */
    static boolean isKnownSite(String url) {
        String host;
        try {
            host = URI.create(url.strip()).getHost();
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (host == null) {
            return false;
        }
        String lower = host.toLowerCase(Locale.ROOT);
        return MemeSite.knownDomains().stream()
                .anyMatch(domain -> lower.equals(domain) || lower.endsWith("." + domain));
    }

    /**
     * 같은 단어·출처의 잠금 키. 출처 글은 사이트·(게시판마다 글 id를 따로 매기는 사이트만) 게시판·글 id로, 아니면 정규화한 주소로 짓는다.
     * 문서를 찾을 때(MemeInterpretationServiceImpl)와 같은 기준이다. 단어와 주소가 길 수 있어서 SHA-256으로 줄인다
     */
    static String sourceKey(String word, String sourceUrl) {
        String source = SourcePost.parse(sourceUrl)
                .map(post -> "post\n" + post.site() + "\n"
                        + (post.site().isPostIdPerSubforum() ? post.subforum() : "") + "\n" + post.postId())
                .orElseGet(() -> "url\n" + SourceUrl.normalize(sourceUrl));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((word + "\n" + source).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    /**
     * 잠금을 푼다. Redis가 끊겨 못 풀어도 예외를 내지 않는다. 저장은 이미 끝났는데 500을 주면 사용자가 다시 눌러 의견이 두 번 등록된다.
     * 못 푼 잠금은 SOURCE_LOCK_TTL 뒤 저절로 풀린다
     */
    private void release(String key, String token) {
        try {
            sourceLock.release(key, token);
        } catch (RuntimeException e) {
            log.warn("출처 잠금을 풀지 못했습니다. {}초 뒤 저절로 풀립니다", SOURCE_LOCK_TTL.toSeconds(), e);
        }
    }

    /** 잠금을 잡고 token을 준다. 다른 요청이 잡고 있으면 SOURCE_LOCK_WAIT까지 기다리고, 그래도 못 잡으면 MEME_SOURCE_BUSY */
    private String acquire(String key) {
        String token = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + SOURCE_LOCK_WAIT.toNanos();
        while (!sourceLock.acquire(key, token, SOURCE_LOCK_TTL)) {
            if (System.nanoTime() >= deadline) {
                throw new BusinessException(MemeErrorCode.MEME_SOURCE_BUSY);
            }
            try {
                Thread.sleep(SOURCE_LOCK_RETRY);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException(MemeErrorCode.MEME_SOURCE_BUSY);
            }
        }
        return token;
    }
}
