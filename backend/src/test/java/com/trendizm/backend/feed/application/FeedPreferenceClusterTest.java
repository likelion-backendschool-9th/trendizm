package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.feed.application.dto.FeedResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.member.application.dto.FurtherOptionResponse;
import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

/**
 * 클러스터 초기값(db/feed-clusters.sql)과 회원 취향의 클러스터 연결을 운영과 같은 SQL로 확인한다.
 * 질문·선택지(db/further-questions.sql)를 먼저 넣고, 초기값 SQL은 두 번 실행해 중복되지 않는지도 본다.
 * 목록(getFeeds)은 트랜잭션을 열지 않아 테스트 트랜잭션 안의 데이터가 보이지 않는다.
 * 그래서 @Transactional을 붙이지 않고 데이터를 커밋한 뒤, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(scripts = {"classpath:db/further-questions.sql", "classpath:db/feed-clusters.sql",
        "classpath:db/feed-clusters.sql"})
@Sql(statements = {"DELETE FROM feed_clusters", "DELETE FROM feeds", "DELETE FROM clusters",
        "DELETE FROM user_profile_values", "DELETE FROM further_question_options", "DELETE FROM further_questions",
        "DELETE FROM user_profile_attributes", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class FeedPreferenceClusterTest {

    @Autowired private FeedService feedService;
    @Autowired private MemberFurtherService furtherService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private ClusterRepository clusterRepository;
    @Autowired private FeedRepository feedRepository;
    @Autowired private FeedClusterRepository feedClusterRepository;

    @Test
    @DisplayName("초기값은 취향 질문의 선택지 이름이 클러스터마다 하나씩이고 모두 비공개다")
    void 초기값() {
        Long memberId = member();
        List<String> labels = furtherService.getFurther(memberId).questions().stream()
                .filter(question -> PreferenceQuestions.CODES.contains(question.code()))
                .flatMap(question -> question.options().stream())
                .map(FurtherOptionResponse::label)
                .distinct()
                .toList();

        List<Cluster> clusters = clusterRepository.findAllByOrderByIdDesc();
        assertThat(clusters).extracting(Cluster::getName).containsExactlyInAnyOrderElementsOf(labels);
        assertThat(clusters).noneMatch(Cluster::isPublic);
        assertThat(clusters).extracting(Cluster::getName).doesNotContain("20대 초반", "YouTube", "숏폼");
    }

    @Test
    @DisplayName("로그인 회원의 피드 목록에는 고른 취향(취미·관심사 등)과 이름이 같은 비공개 초기값 클러스터의 피드도 나온다")
    void 취향_클러스터() {
        Long memberId = member();
        answer(memberId, "hobbies:게임", "interests:음식", "ageGroup:20대 초반");
        Long gameFeed = feed("game1", clusterRepository.findByName("게임").orElseThrow());
        feed("travel1", clusterRepository.findByName("여행").orElseThrow()); // 고르지 않은 취향의 피드
        // 공개 클러스터가 하나도 없으면 목록은 FEED_NOT_OPEN이라 하나 둔다
        Cluster open = Cluster.create("공개 클러스터");
        open.open();
        Long openFeed = feed("open1", clusterRepository.save(open));

        // 고른 취향 중 클러스터에 피드가 있는 것은 게임뿐이다(음식은 피드 없음, 20대 초반은 클러스터가 아니다). 여행은 고르지 않았다
        assertThat(ids(feedService.getFeeds(memberId, null, null, 20))).containsExactlyInAnyOrder(openFeed, gameFeed);
        assertThat(ids(feedService.getFeeds(null, null, null, 20))).containsExactly(openFeed);
    }

    private Long member() {
        return memberRepository.save(Member.create("feed@test.com", "encoded", "피드회원", false)).getId();
    }

    /** 고를 값을 "항목:이름"으로 받아 사용자화 정보로 저장한다 */
    private void answer(Long memberId, String... answers) {
        Map<List<String>, Long> options = new HashMap<>();
        for (FurtherQuestionResponse question : furtherService.getFurther(memberId).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
        List<Long> optionIds = new ArrayList<>();
        for (String answer : answers) {
            optionIds.add(options.get(List.of(answer.split(":", 2))));
        }
        furtherService.saveFurther(memberId, optionIds);
    }

    private Long feed(String externalId, Cluster cluster) {
        Feed feed = feedRepository.save(Feed.create(FeedPlatform.youtube, externalId, FeedFormat.SHORT,
                cluster.getName() + " 영상", null, null, "https://www.youtube.com/shorts/" + externalId, null, null,
                LocalDateTime.of(2026, 12, 1, 9, 0)));
        feedClusterRepository.save(FeedCluster.create(feed.getId(), cluster.getId(), 80));
        return feed.getId();
    }

    private static List<Long> ids(FeedsResponse page) {
        return page.content().stream().map(FeedResponse::id).toList();
    }
}
