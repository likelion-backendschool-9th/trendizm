package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.application.port.out.external.ItemViewStore;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 조회수가 다른 요청과 겹칠 때. 요청마다 트랜잭션이 따로여야 해서 @Transactional 없이 돌리고, 만든 글은 직접 지운다 */
@SpringBootTest
class ItemViewCountTest {

    private static final Long VIEWER = 7L;

    @Autowired private ItemService itemService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private ItemViewStore viewStore;

    private Long questionId;

    @BeforeEach
    void setUp() {
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(1L, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM item_questions WHERE id = ?", questionId);
    }

    @Test
    @DisplayName("여러 명이 동시에 봐도 모두 센다")
    void 동시_조회() throws Exception {
        int viewers = 20;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> views = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(viewers)) {
            for (int i = 0; i < viewers; i++) {
                views.add(executor.submit(() -> {
                    start.await();
                    return itemService.getQuestion(questionId, null);
                }));
            }
            start.countDown();
            for (Future<?> view : views) {
                view.get(30, TimeUnit.SECONDS);
            }
        }

        assertThat(column("view_count")).isEqualTo(String.valueOf(viewers));
    }

    @Test
    @DisplayName("글을 읽은 뒤 조회수를 올리기 전에 관리자가 숨기면 숨김이 유지되고, 본 사람에게는 없는 글이다")
    void 조회_중_숨김() {
        TransactionTemplate otherRequest = new TransactionTemplate(transactionManager);
        otherRequest.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        given(viewStore.markViewed(any(), any())).willAnswer(invocation -> {
            otherRequest.executeWithoutResult(status -> itemService.changeQuestionVisibility(questionId, false));
            return true;
        });

        assertThatThrownBy(() -> itemService.getQuestion(questionId, VIEWER))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ItemErrorCode.ITEM_QUESTION_NOT_FOUND);
        assertThat(column("status")).isEqualTo("HIDDEN");
    }

    private String column(String name) {
        return jdbcTemplate.queryForObject("SELECT " + name + " FROM item_questions WHERE id = ?", String.class, questionId);
    }
}
