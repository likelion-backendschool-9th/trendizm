package com.trendizm.backend.embedding.application.port.in;

import com.trendizm.backend.embedding.application.dto.EmbeddingMatchResponse;
import com.trendizm.backend.embedding.application.dto.command.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.embedding.application.port.out.EmbeddingRepository;
import com.trendizm.backend.embedding.application.port.out.external.EmbeddingGenerator;
import com.trendizm.backend.embedding.application.port.out.external.VectorStore;
import com.trendizm.backend.embedding.domain.entity.Embedding;
import com.trendizm.backend.embedding.domain.enums.EmbeddingTask;
import com.trendizm.backend.global.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmbeddingServiceImpl implements EmbeddingService {

    /**
     * 임베딩할 텍스트 최대 길이(글자). Gemini 임베딩 입력 한도(2,048토큰) 안에 들도록 넉넉히 잡았다. 넘으면 앞부분만 쓴다
     */
    static final int MAX_TEXT_LENGTH = 1500;

    /** 검색 결과 최대 개수 */
    static final int MAX_SEARCH_LIMIT = 50;

    private final EmbeddingRepository embeddingRepository;
    private final EmbeddingGenerator embeddingGenerator;
    private final VectorStore vectorStore;
    private final TransactionTemplate transactionTemplate;

    /**
     * AI 기능 스위치. 기본 꺼짐이라 API 키가 있어도 이 값을 켜지 않으면 Gemini를 부르지 않는다(팀원 로컬의 불필요한 비용을 막는다).
     * 운영은 환경 변수 TRENDIZM_AI_ENABLED, 로컬은 루트 .env의 TRENDIZM_AI_ENABLED로 켠다
     */
    @Value("${trendizm.ai.enabled:${TRENDIZM_AI_ENABLED:false}}")
    private boolean aiEnabled;

    /**
     * 설정만 보므로 트랜잭션을 열지 않는다(SUPPORTS). 클래스의 readOnly 트랜잭션을 따르면 DB 연결을 빌리는데,
     * 커밋 직후 이벤트 리스너(요청 스레드가 아직 연결을 쥔 상태)에서 부르면 요청 하나가 연결 두 개를 쓰게 되어
     * 투표가 연결 풀 크기만큼 몰릴 때 모두 멈춘다
     */
    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean isEnabled() {
        return aiEnabled && embeddingGenerator.isConfigured();
    }

    /**
     * Gemini 호출은 트랜잭션 밖에서 하고(NOT_SUPPORTED), 저장만 짧은 트랜잭션으로 한다.
     * 같은 대상을 거의 동시에 처음 저장하면 (target, target_id) UNIQUE에 한쪽이 막히는데, 그때는 한 번 더 시도해 수정으로 저장한다
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void save(SaveEmbeddingCommand command) {
        if (!isEnabled() || command.text() == null || command.text().isBlank()) {
            return;
        }
        String text = truncate(command.text().strip());
        String hash = sha256(text);
        String model = embeddingGenerator.model();
        boolean unchanged = embeddingRepository.findByTargetAndTargetId(command.target(), command.targetId())
                .filter(found -> found.isSame(hash, model))
                .isPresent();
        if (unchanged) {
            return;
        }
        float[] vector = embeddingGenerator.embed(text, EmbeddingTask.DOCUMENT);
        try {
            store(command, hash, model, vector);
        } catch (DataIntegrityViolationException e) {
            store(command, hash, model, vector);
        }
    }

    private void store(SaveEmbeddingCommand command, String hash, String model, float[] vector) {
        transactionTemplate.executeWithoutResult(status -> {
            embeddingRepository.findByTargetAndTargetId(command.target(), command.targetId())
                    .ifPresentOrElse(
                            found -> found.change(hash, model),
                            () -> embeddingRepository.saveAndFlush(
                                    Embedding.create(command.target(), command.targetId(), hash, model)));
            vectorStore.save(command.target(), command.targetId(), vector);
        });
    }

    @Override
    @Transactional
    public void delete(String target, Long targetId) {
        embeddingRepository.deleteByTargetAndTargetId(target, targetId);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<EmbeddingMatchResponse> search(String target, String question, int limit) {
        if (!isEnabled()) {
            throw new BusinessException(EmbeddingErrorCode.EMBEDDING_DISABLED);
        }
        if (question == null || question.isBlank()) {
            return List.of();
        }
        float[] query = embeddingGenerator.embed(truncate(question.strip()), EmbeddingTask.QUERY);
        int size = Math.clamp(limit, 1, MAX_SEARCH_LIMIT);
        return vectorStore.search(target, embeddingGenerator.model(), query, size);
    }

    private static String truncate(String text) {
        return text.length() <= MAX_TEXT_LENGTH ? text : text.substring(0, MAX_TEXT_LENGTH);
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}
