package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedCollectService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import com.trendizm.backend.global.error.BusinessException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * 피드 수집 중에는 조건에 맞는 전체 공개·비공개를 막는다(#311 리뷰).
 * 수집은 클러스터를 비공개로 계속 만들어서, 그 사이 전체를 바꾸면 관리자가 보지 않은 새 클러스터까지 바뀐다.
 * 실제 수집(파이프라인)을 돌리지 않고 수집 상태만 바꾸려고 FeedCollectService를 목으로 둔다.
 */
@SpringBootTest
@Transactional
class ClusterBulkWhileCollectingTest {

    @Autowired private ClusterService clusterService;
    @Autowired private ClusterRepository clusterRepository;
    @MockitoBean private FeedCollectService feedCollectService;

    private Long food;

    @BeforeEach
    void setUp() {
        food = clusterRepository.save(Cluster.create("맛집")).getId();
    }

    @Test
    @DisplayName("수집 중이면 전체 공개·비공개는 FEED_COLLECT_RUNNING이고 아무것도 바꾸지 않는다")
    void 수집_중에는_전체_변경_불가() {
        given(feedCollectService.getCollectStatus()).willReturn(progress(FeedCollectJobState.RUNNING));

        assertThatThrownBy(() -> clusterService.openAll(null, null, 1))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(FeedErrorCode.FEED_COLLECT_RUNNING);
        assertThatThrownBy(() -> clusterService.closeAll(null, null, 1))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(FeedErrorCode.FEED_COLLECT_RUNNING);
        assertThat(clusterRepository.findByIdIn(List.of(food))).singleElement()
                .satisfies(cluster -> assertThat(cluster.isPublic()).isFalse());
    }

    @Test
    @DisplayName("수집이 끝났으면 전체 공개가 된다. id 목록으로 바꾸는 기존 API는 수집 중에도 된다")
    void 수집이_아니면_전체_변경() {
        given(feedCollectService.getCollectStatus()).willReturn(progress(FeedCollectJobState.COMPLETED));
        assertThat(clusterService.openAll(null, null, 1).changed()).isEqualTo(1);

        given(feedCollectService.getCollectStatus()).willReturn(progress(FeedCollectJobState.RUNNING));
        assertThat(clusterService.closeClusters(List.of(food))).singleElement()
                .satisfies(cluster -> assertThat(cluster.isPublic()).isFalse());
    }

    private static AdminFeedsStatusResponse progress(FeedCollectJobState state) {
        return new AdminFeedsStatusResponse(state, Instant.now(), null, 0, 0, 0, 0, List.of(), 0, 0, 0, List.of(), null,
                0, 0, 0, 0, 0, 0, null, List.of(), List.of());
    }
}
