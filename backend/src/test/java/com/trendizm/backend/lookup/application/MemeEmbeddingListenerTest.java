package com.trendizm.backend.lookup.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeTitleChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.domain.entity.Meme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 이벤트는 커밋된 뒤(AFTER_COMMIT) 다른 스레드에서 받는다. 테스트 트랜잭션을 쓰지 않고 직접 커밋해서 확인한다.
 * 없는 문서 id(-1)를 보내 refresh가 "없으면 지운다"로 가게 해서 DB에 데이터를 남기지 않는다.
 */
@SpringBootTest
class MemeEmbeddingListenerTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private EmbeddingService embeddingService;

    private void publishAndCommit(Object event) {
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    @Test
    @DisplayName("의견 변경·숨김 변경·제목 변경 이벤트가 커밋되면 비동기로 그 문서의 임베딩을 맞춘다")
    void 커밋_뒤_임베딩() {
        when(embeddingService.isEnabled()).thenReturn(true);

        publishAndCommit(new MemeOpinionsChangedEvent(-1L));
        publishAndCommit(new MemeVisibilityChangedEvent(-2L));
        publishAndCommit(new MemeTitleChangedEvent(-5L));

        verify(embeddingService, timeout(3000)).delete(Meme.TABLE_NAME, -1L);
        verify(embeddingService, timeout(3000)).delete(Meme.TABLE_NAME, -2L);
        verify(embeddingService, timeout(3000)).delete(Meme.TABLE_NAME, -5L);
    }

    @Test
    @DisplayName("롤백되면 받지 않고, AI 기능이 꺼져 있으면 받아도 아무것도 하지 않는다")
    void 롤백_또는_꺼짐() {
        when(embeddingService.isEnabled()).thenReturn(true);
        transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(new MemeOpinionsChangedEvent(-3L));
            status.setRollbackOnly();
        });
        when(embeddingService.isEnabled()).thenReturn(false);
        publishAndCommit(new MemeOpinionsChangedEvent(-4L));
        publishAndCommit(new MemeTitleChangedEvent(-6L));

        verify(embeddingService, after(1000).never()).delete(anyString(), anyLong());
        verify(embeddingService, never()).save(any());
    }
}
