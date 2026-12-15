package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.application.port.out.external.FeedScore;
import com.trendizm.backend.feed.application.port.out.external.FeedStatusCount;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 구현체는 adapter/out/persistence/JpaFeedRepository (Spring Data가 자동 구현).
 * 메서드 이름을 Spring Data 규칙(findByXxx 등)대로 추가하면 쿼리를 따로 쓰지 않아도 된다.
 */
public interface FeedRepository {

    /** 커서가 없을 때(처음부터) 넘기는 게시일. 모든 피드가 이보다 이르다 */
    LocalDateTime FIRST_PAGE_PUBLISHED_AT = LocalDateTime.of(9999, 12, 31, 23, 59, 59);

    Feed save(Feed feed);

    Optional<Feed> findById(Long id);

    Page<Feed> findAll(Pageable pageable);

    void delete(Feed feed);

    /** 같은 플랫폼의 같은 영상이 이미 있으면 true */
    boolean existsByPlatformAndExternalId(FeedPlatform platform, String externalId);

    /** 그 플랫폼에서 영상 ID가 externalIds 중 하나인 피드. 피드 수집이 이미 저장한 영상을 대상에서 뺄 때 쓴다 */
    List<Feed> findByPlatformAndExternalIdIn(FeedPlatform platform, Collection<String> externalIds);

    /** 모든 피드(숨긴 피드 포함)의 썸네일 파일명. 없는(null) 값은 뺀다. 구현은 JpaFeedRepository의 @Query */
    List<String> findAllThumbnails();

    /** id가 ids 중 하나이고 상태가 status인 피드. 순서는 정하지 않는다 */
    List<Feed> findByIdInAndStatus(Collection<Long> ids, FeedStatus status);

    /** 상태별 피드 수(관리자 현황). 피드가 없는 상태는 빠진다. 한 쿼리로 세서 숫자끼리 어긋나지 않는다 */
    List<FeedStatusCount> countGroupByStatus();

    /**
     * 관리자 목록. statuses·formats·platforms는 비어 있으면 안 된다(거르지 않으려면 허용 값 전부).
     * keyword가 빈 문자열이면 검색하지 않는다. 있으면 제목·게시자 이름에 그 글자가 있는 피드(대소문자 무시, %·_는 글자 그대로).
     * 정렬은 pageable로 정한다. 구현은 JpaFeedRepository의 @Query
     */
    Page<Feed> findForAdmin(Collection<FeedStatus> statuses, Collection<FeedFormat> formats,
                            Collection<FeedPlatform> platforms, String keyword, Pageable pageable);

    /**
     * 관리자 목록을 게시일 최신순으로 준다. 조건은 findForAdmin과 같다.
     * 게시일이 없으면 1970-01-01로 보아 맨 뒤이고, 같으면 id 내림차순이다(사용자 피드의 SORT_PUBLISHED_AT).
     * pageable에는 정렬을 넣지 않는다. 구현은 JpaFeedRepository의 @Query
     */
    Page<Feed> findForAdminOrderByPublishedAt(Collection<FeedStatus> statuses, Collection<FeedFormat> formats,
                                              Collection<FeedPlatform> platforms, String keyword, Pageable pageable);

    // 아래 두 목록은 피드 ↔ 클러스터(feed_clusters)를 거쳐 걸러서 메서드 이름으로 쓸 수 없다. 구현은 JpaFeedRepository의 @Query.
    // 커서(keyset) 방식이다. after* 값으로 받은 피드 바로 다음부터 pageable 크기만큼 준다(pageable은 첫 페이지만 쓴다).
    // 처음부터 볼 때는 afterScore Long.MAX_VALUE, afterPublishedAt FIRST_PAGE_PUBLISHED_AT, afterId Long.MAX_VALUE를 넘긴다.
    // 게시일은 정렬용 게시일(Feed.getSortPublishedAt, 모르면 Feed.UNKNOWN_PUBLISHED_AT)로 정렬하고 비교한다.
    // 형식이 formats(비어 있으면 안 된다) 중 하나인 피드만 준다. 모두 보려면 FeedFormat 전부를 넘긴다.
    // 열린 클러스터: 공개 클러스터(clusters.public = true)와 preferenceClusterIds(회원 취향과 이름이 같은 클러스터).
    // preferenceClusterIds는 비어 있으면 안 된다. 없으면 없는 클러스터 id(NO_CLUSTERS)를 넘긴다.

    /**
     * 개인화 목록: 상태가 status이고 userId 회원의 클러스터(user_clusters) 중 열린 클러스터에 이어진 피드.
     * 회원 클러스터라도 열리지 않은 클러스터(관리자가 닫았거나 아직 검토하지 않은 비공개 클러스터)는 쓰지 않는다.
     * 점수(맞는 열린 클러스터마다 회원 연관도 × 피드 연관도의 합) 높은 순, 같으면 게시일 최신순, 같으면 id 내림차순
     */
    List<FeedScore> findPersonalFeedScores(Long userId, Collection<Long> preferenceClusterIds, FeedStatus status,
                                           Collection<FeedFormat> formats, long afterScore,
                                           LocalDateTime afterPublishedAt, Long afterId, Pageable pageable);

    /**
     * 공개 목록: 상태가 status이고 열린 클러스터에 이어진 피드. 단 excludeUserId 회원의 클러스터 중 열린 클러스터에
     * 이어진 피드(개인화 목록에 나오는 피드)는 뺀다. 빼지 않으려면 없는 회원 id(NO_USER)를 넘긴다.
     * 게시일 최신순, 같으면 id 내림차순. 맞는 클러스터가 여러 개여도 피드는 한 번만 나온다
     */
    List<Feed> findOpenFeeds(Collection<Long> preferenceClusterIds, Long excludeUserId, FeedStatus status,
                             Collection<FeedFormat> formats, LocalDateTime afterPublishedAt, Long afterId,
                             Pageable pageable);

    /**
     * 클러스터로 거른 목록(피드 화면의 칩): 상태가 status이고 clusterIds 중 열린 클러스터에 하나라도 이어진 피드(OR).
     * 개인화 점수는 쓰지 않고 게시일 최신순, 같으면 id 내림차순이다. 맞는 클러스터가 여러 개여도 피드는 한 번만 나온다.
     * clusterIds는 비어 있으면 안 된다. 열리지 않은 클러스터(비공개, 없는 id)는 거르는 데 쓰지 않는다
     */
    List<Feed> findClusterFeeds(Collection<Long> clusterIds, Collection<Long> preferenceClusterIds, FeedStatus status,
                                Collection<FeedFormat> formats, LocalDateTime afterPublishedAt, Long afterId,
                                Pageable pageable);

    /** findOpenFeeds에서 아무 피드도 빼지 않을 때 넘기는 회원 id. 회원 id는 1부터다 */
    Long NO_USER = 0L;

    /** 회원 취향과 이름이 같은 클러스터가 없을 때 preferenceClusterIds로 넘긴다. 클러스터 id는 1부터다 */
    List<Long> NO_CLUSTERS = List.of(0L);
}
