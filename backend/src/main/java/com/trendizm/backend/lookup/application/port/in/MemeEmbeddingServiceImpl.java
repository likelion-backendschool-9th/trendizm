package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.embedding.application.dto.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeEmbeddingBackfillResult;
import com.trendizm.backend.lookup.application.dto.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.dto.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 밈 문서 임베딩. 호출 방향은 lookup → embedding만이다.
 * - 이벤트는 문서·의견 저장이 커밋된 뒤에(AFTER_COMMIT) 다른 스레드에서(@Async) 받는다. Gemini 호출이 요청을 느리게 하지 않고,
 *   실패해도 글 저장에는 영향이 없다(로그만 남긴다). 실패한 문서는 관리자 채우기(backfill)로 다시 맞춘다.
 * - AI 기능이 꺼져 있으면(EmbeddingService.isEnabled) 이벤트를 받아도 아무것도 하지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeEmbeddingServiceImpl implements MemeEmbeddingService {

    /** 임베딩 텍스트에 넣을 신뢰도 상위 공개 의견 수 */
    static final int TOP_OPINIONS = 3;

    /** 한 번에 채울 수 있는 최대 문서 수. Gemini를 문서마다 부르므로 요청 하나가 너무 길어지지 않게 막는다 */
    static final int MAX_BACKFILL_LIMIT = 100;

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    /** 다른 도메인(embedding)은 in 포트로만 부른다 */
    private final EmbeddingService embeddingService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onOpinionsChanged(MemeOpinionsChangedEvent event) {
        refreshQuietly(event.memeId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onVisibilityChanged(MemeVisibilityChangedEvent event) {
        refreshQuietly(event.memeId());
    }

    /** 비동기라 호출한 쪽에 오류가 전달되지 않는다. 임베딩은 없어도 글은 정상이므로 기록만 한다 */
    private void refreshQuietly(Long memeId) {
        if (!embeddingService.isEnabled()) {
            return;
        }
        try {
            refresh(memeId);
        } catch (RuntimeException e) {
            log.warn("밈 임베딩 저장 실패 memeId={}", memeId, e);
        }
    }

    /** 숨긴 문서면 임베딩을 지우므로(쓰기) 쓰기 트랜잭션이다. Gemini 호출은 EmbeddingService.save가 트랜잭션 밖에서 한다 */
    @Override
    @Transactional
    public void refresh(Long memeId) {
        Optional<Meme> meme = memeRepository.findById(memeId).filter(found -> !found.isHidden());
        if (meme.isEmpty()) {
            embeddingService.delete(Meme.TABLE_NAME, memeId);
            return;
        }
        List<MemeInterpretation> opinions = interpretationRepository
                .findByMemeIdOrderByTrust(memeId, PageRequest.of(0, TOP_OPINIONS))
                .getContent();
        embeddingService.save(new SaveEmbeddingCommand(Meme.TABLE_NAME, memeId, embeddingText(meme.get(), opinions)));
    }

    /**
     * 한 번에 최대 limit개만 하고 다음 시작점을 돌려준다. 텍스트가 그대로인 문서는 Gemini를 부르지 않아 다시 돌려도 비용이 거의 없다.
     * 관리자가 드물게 쓰는 작업이라 트랜잭션 하나로 처리한다(숨긴 문서는 대상이 아니지만 refresh가 쓰기를 할 수 있다)
     */
    @Override
    @Transactional
    public MemeEmbeddingBackfillResult backfill(Long afterId, int limit) {
        if (!embeddingService.isEnabled()) {
            throw new BusinessException(MemeErrorCode.MEME_EMBEDDING_DISABLED);
        }
        int size = Math.clamp(limit, 1, MAX_BACKFILL_LIMIT);
        List<Meme> memes = memeRepository.findByIdGreaterThanAndStatusInOrderByIdAsc(
                afterId == null ? 0L : afterId, Meme.VISIBLE_STATUSES, PageRequest.of(0, size));
        for (Meme meme : memes) {
            refresh(meme.getId());
        }
        Long next = memes.size() < size ? null : memes.getLast().getId();
        return new MemeEmbeddingBackfillResult(memes.size(), next);
    }

    /**
     * 예:
     * 단어: 럭키비키
     * 제목: 원영적 사고 모음
     * 의견:
     * - 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말
     */
    static String embeddingText(Meme meme, List<MemeInterpretation> opinions) {
        StringBuilder text = new StringBuilder("단어: ").append(meme.getWord());
        if (meme.getTitle() != null && !meme.getTitle().isBlank()) {
            text.append("\n제목: ").append(meme.getTitle().strip());
        }
        if (!opinions.isEmpty()) {
            text.append("\n의견:");
            for (MemeInterpretation opinion : opinions) {
                text.append("\n- ").append(opinion.getMeaning().strip());
                if (opinion.getContent() != null && !opinion.getContent().isBlank()) {
                    text.append(": ").append(opinion.getContent().strip());
                }
            }
        }
        return text.toString();
    }
}
