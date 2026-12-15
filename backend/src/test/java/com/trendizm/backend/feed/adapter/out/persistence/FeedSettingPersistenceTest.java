package com.trendizm.backend.feed.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.feed.application.port.out.FeedClickRepository;
import com.trendizm.backend.feed.application.port.out.FeedCollectStatusRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.domain.entity.FeedClick;
import com.trendizm.backend.feed.domain.entity.FeedCollectStatus;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/** feed_collect_statuses·user_clusters·feed_clicks 저장소의 조회, 변경 감지 저장, 유니크 제약을 실제 DB로 확인한다 */
@SpringBootTest
@Transactional
class FeedSettingPersistenceTest {

    @Autowired
    private FeedCollectStatusRepository collectStatusRepository;

    @Autowired
    private UserClusterRepository userClusterRepository;

    @Autowired
    private FeedClickRepository feedClickRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("플랫폼으로 수집 설정을 찾고, 수집 여부와 설정을 바꾸면 변경 감지로 저장된다")
    void 수집_설정_찾기와_변경() {
        collectStatusRepository.save(FeedCollectStatus.create(FeedPlatform.youtube, 100, "viewCount", 2, false));
        collectStatusRepository.save(FeedCollectStatus.create(FeedPlatform.instagram, 30, null, null, true));
        entityManager.flush();
        entityManager.clear();

        FeedCollectStatus youtube = collectStatusRepository.findByPlatform(FeedPlatform.youtube).orElseThrow();
        assertThat(youtube.getCount()).isEqualTo(100);
        assertThat(youtube.getSortOrder()).isEqualTo("viewCount");
        assertThat(youtube.getTimes()).isEqualTo(2);
        assertThat(youtube.isStatus()).isFalse();
        assertThat(collectStatusRepository.findByPlatform(FeedPlatform.x)).isEmpty();

        youtube.changeStatus(true);
        youtube.updateSettings(50, null, 4);
        entityManager.flush();
        entityManager.clear();

        FeedCollectStatus changed = collectStatusRepository.findByPlatform(FeedPlatform.youtube).orElseThrow();
        assertThat(changed.isStatus()).isTrue();
        assertThat(changed.getCount()).isEqualTo(50);
        assertThat(changed.getSortOrder()).isNull();
        assertThat(changed.getTimes()).isEqualTo(4);
        assertThat(collectStatusRepository.findByPlatform(FeedPlatform.instagram).orElseThrow().getCount())
                .isEqualTo(30);
    }

    @Test
    @DisplayName("수집 설정은 플랫폼마다 한 줄만 둔다")
    void 수집_설정_플랫폼_중복() {
        collectStatusRepository.save(FeedCollectStatus.create(FeedPlatform.youtube, 100, null, null, true));
        entityManager.flush();

        assertThatThrownBy(() -> {
            collectStatusRepository.save(FeedCollectStatus.create(FeedPlatform.youtube, 50, null, null, false));
            entityManager.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class,
                org.hibernate.exception.ConstraintViolationException.class);
    }

    @Test
    @DisplayName("회원의 클러스터를 찾고 센다. insertIfAbsent는 없을 때만 넣고, 지정한 클러스터만 지운다")
    void 사용자_클러스터() {
        UserCluster saved = userClusterRepository.save(UserCluster.create(1L, 10L, 100));
        userClusterRepository.save(UserCluster.create(1L, 11L, 50));
        userClusterRepository.save(UserCluster.create(2L, 10L, 30));
        entityManager.flush();
        entityManager.clear();

        assertThat(userClusterRepository.insertIfAbsent(1L, 12L, 7)).isEqualTo(1);
        assertThat(userClusterRepository.insertIfAbsent(1L, 10L, 1)).isZero();
        assertThat(userClusterRepository.countByUserId(1L)).isEqualTo(3);
        assertThat(userClusterRepository.findByUserId(1L))
                .extracting(UserCluster::getClusterId, UserCluster::getRelevance)
                .containsExactlyInAnyOrder(tuple(10L, 100), tuple(11L, 50), tuple(12L, 7));
        assertThat(userClusterRepository.findByUserId(1L)).extracting(UserCluster::getId).contains(saved.getId());

        assertThat(userClusterRepository.deleteByUserIdAndClusterIdIn(1L, List.of(10L, 12L))).isEqualTo(2);
        assertThat(userClusterRepository.findByUserId(1L)).extracting(UserCluster::getClusterId).containsExactly(11L);
        assertThat(userClusterRepository.countByUserId(2L)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 회원에게 같은 클러스터는 한 번만 잇는다")
    void 사용자_클러스터_중복() {
        userClusterRepository.save(UserCluster.create(1L, 10L, 100));
        entityManager.flush();

        assertThatThrownBy(() -> {
            userClusterRepository.save(UserCluster.create(1L, 10L, 50));
            entityManager.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class,
                org.hibernate.exception.ConstraintViolationException.class);
    }

    @Test
    @DisplayName("피드 클릭은 UUID id로 넣고, 회원·피드마다 한 줄이다. 잠가서 찾고, 최근에 누른 순으로 읽는다")
    void 피드_클릭() {
        LocalDateTime nine = LocalDateTime.of(2026, 12, 7, 9, 0);
        Instant now = Instant.parse("2026-12-07T00:00:00Z");
        FeedClick first = FeedClick.create(1L, 100L, 2, nine, now);
        assertThat(feedClickRepository.insertIfAbsent(first.getId(), 1L, 100L, nine, 2)).isEqualTo(1);
        FeedClick other = FeedClick.create(1L, 100L, 5, nine, now);
        assertThat(feedClickRepository.insertIfAbsent(other.getId(), 1L, 100L, nine.plusHours(1), 5)).isZero();
        feedClickRepository.save(FeedClick.create(1L, 101L, 1, nine.plusMinutes(1), now));
        feedClickRepository.save(FeedClick.create(1L, 102L, 1, nine.minusMinutes(1), now));
        feedClickRepository.save(FeedClick.create(2L, 100L, 1, nine, now));
        entityManager.flush();
        entityManager.clear();

        List<FeedClick> locked = feedClickRepository.findByUserIdAndFeedIdInForUpdate(1L, List.of(100L, 102L, 999L));
        assertThat(locked).extracting(FeedClick::getFeedId).containsExactlyInAnyOrder(100L, 102L);
        FeedClick row = locked.stream().filter(click -> click.getFeedId() == 100L).findFirst().orElseThrow();
        assertThat(row.getId()).isEqualTo(first.getId());
        assertThat(row.getClickCount()).isEqualTo(2);

        row.addClicks(3, nine.plusMinutes(5));
        entityManager.flush();
        entityManager.clear();

        assertThat(feedClickRepository.findByUserIdOrderByLastClickedAtDesc(1L, PageRequest.of(0, 2)))
                .extracting(FeedClick::getFeedId, FeedClick::getClickCount)
                .containsExactly(tuple(100L, 5), tuple(101L, 1));
    }

    @Test
    @DisplayName("피드 클릭은 같은 회원·피드로 두 줄을 만들 수 없다")
    void 피드_클릭_중복() {
        LocalDateTime nine = LocalDateTime.of(2026, 12, 7, 9, 0);
        feedClickRepository.save(FeedClick.create(1L, 100L, 1, nine, Instant.now()));
        entityManager.flush();

        assertThatThrownBy(() -> {
            feedClickRepository.save(FeedClick.create(1L, 100L, 1, nine, Instant.now()));
            entityManager.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class,
                org.hibernate.exception.ConstraintViolationException.class);
    }
}
