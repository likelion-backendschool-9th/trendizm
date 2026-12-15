package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.FeedResponse;
import com.trendizm.backend.feed.application.dto.FeedsCategoriesResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.FeedType;
import com.trendizm.backend.feed.application.port.in.lib.FeedCursor;
import com.trendizm.backend.feed.application.port.in.lib.FeedCursor.OpenKey;
import com.trendizm.backend.feed.application.port.in.lib.FeedCursor.PersonalKey;
import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.application.port.out.external.FeedScore;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 피드 조회(FeedService 주석) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedServiceImpl implements FeedService {

    /** 일반 조회에 나오는 상태. 관리자가 숨긴 피드(HIDDEN)는 뺀다 */
    private static final FeedStatus SHOWN = FeedStatus.PUBLIC;

    /** 개인화 목록의 최대 몫. 열린 회원 클러스터가 FULL_SHARE_CLUSTERS개 이상이면 이만큼이다 */
    static final double MAX_PERSONAL_SHARE = 0.7;

    /** 개인화 몫이 최대가 되는 열린 회원 클러스터 수. 적으면 그 비율만큼 줄인다 */
    static final int FULL_SHARE_CLUSTERS = 50;

    private final FeedRepository feedRepository;
    private final ClusterRepository clusterRepository;
    private final UserClusterRepository userClusterRepository;
    private final FeedClickService feedClickService;
    /** 다른 도메인(member)은 in 포트로만 부른다 */
    private final MemberService memberService;

    @Override
    public List<FeedsCategoriesResponse> getCategories() {
        return Arrays.stream(FeedPlatform.values()).map(FeedsCategoriesResponse::of).toList();
    }

    /**
     * 트랜잭션을 열지 않는다(NOT_SUPPORTED). 처음부터 부르면 먼저 클릭을 반영하는데(쓰기, 따로 트랜잭션을 연다),
     * 읽기 전용 트랜잭션 안에서 부르면 DB 연결을 둘 잡는다. 조회는 저장소 메서드마다 읽기 전용으로 돈다
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FeedsResponse getFeeds(Long viewerId, FeedType type, String cursor, int size) {
        FeedCursor position = FeedCursor.parse(cursor)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_INVALID_CURSOR));
        Set<FeedFormat> formats = formatsOf(type);
        if (!clusterRepository.existsByIsPublicTrue()) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_OPEN);
        }
        if (viewerId != null && cursor == null) {
            feedClickService.flushClicks(viewerId);
        }
        List<Long> preferenceClusterIds = preferenceClusterIds(viewerId);
        long userClusterCount = viewerId == null ? 0
                : userClusterRepository.countOpenByUserId(viewerId, preferenceClusterIds);

        // 한쪽이 모자라면 다른 쪽으로 채우므로 양쪽 다 size개까지 쓸 수 있다. 하나 더 읽어 다음이 있는지 안다
        PageRequest fetch = PageRequest.of(0, size + 1);
        Deque<FeedScore> personal = new ArrayDeque<>(userClusterCount == 0 ? List.of()
                : findPersonal(viewerId, preferenceClusterIds, formats, position.personal(), fetch));
        Deque<Feed> open = new ArrayDeque<>(findOpen(preferenceClusterIds, userClusterCount == 0 ? null : viewerId,
                formats, position.open(), fetch));
        Map<Long, Feed> personalFeeds = personal.isEmpty() ? Map.of()
                : feedRepository.findByIdInAndStatus(personal.stream().map(FeedScore::feedId).toList(), SHOWN).stream()
                        .collect(Collectors.toMap(Feed::getId, Function.identity()));

        int personalSlots = (int) Math.round(size * personalShare(userClusterCount));
        List<FeedResponse> content = new ArrayList<>(size);
        PersonalKey lastPersonal = position.personal();
        OpenKey lastOpen = position.open();
        for (int i = 0; i < size && !(personal.isEmpty() && open.isEmpty()); i++) {
            // size칸에 personalSlots개를 고르게 둔다: i번째 칸까지의 몫이 늘어나는 칸이 개인화 칸이다
            boolean personalTurn = (long) (i + 1) * personalSlots / size > (long) i * personalSlots / size;
            if ((personalTurn && !personal.isEmpty()) || open.isEmpty()) {
                FeedScore next = personal.poll();
                lastPersonal = new PersonalKey(next.score(), next.sortPublishedAt(), next.feedId());
                Feed feed = personalFeeds.get(next.feedId());
                if (feed != null) { // 두 조회 사이에 숨겼으면 건너뛴다
                    content.add(FeedResponse.from(feed));
                }
            } else {
                Feed next = open.poll();
                lastOpen = new OpenKey(next.getSortPublishedAt(), next.getId());
                content.add(FeedResponse.from(next));
            }
        }
        boolean more = !personal.isEmpty() || !open.isEmpty();
        return new FeedsResponse(content, more ? new FeedCursor(lastPersonal, lastOpen).format() : null);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FeedsResponse getClusterFeeds(Long viewerId, FeedType type, Collection<Long> clusterIds, String cursor,
                                         int size) {
        FeedCursor position = FeedCursor.parse(cursor)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_INVALID_CURSOR));
        if (!clusterRepository.existsByIsPublicTrue()) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_OPEN);
        }
        // 모아 둔 클릭은 반영하지 않는다(getFeeds와 다르다). 칩을 누를 때마다 부르는데, 여기서 반영하면 회원 클러스터가 다시 계산돼
        // 거르는 도중에 칩 목록이 바뀐다. 반영은 피드 페이지에 새로 들어올 때(getFeeds)와 스케줄러가 한다
        OpenKey after = position.open();
        List<Feed> feeds = feedRepository.findClusterFeeds(clusterIds, preferenceClusterIds(viewerId), SHOWN,
                formatsOf(type), after == null ? FeedRepository.FIRST_PAGE_PUBLISHED_AT : after.publishedAt(),
                after == null ? Long.MAX_VALUE : after.id(), PageRequest.of(0, size + 1));
        List<Feed> page = feeds.subList(0, Math.min(size, feeds.size()));
        String next = null;
        if (feeds.size() > size) {
            Feed last = page.get(page.size() - 1);
            next = new FeedCursor(null, new OpenKey(last.getSortPublishedAt(), last.getId())).format();
        }
        return new FeedsResponse(page.stream().map(FeedResponse::from).toList(), next);
    }

    /** 개인화 목록의 몫: MAX_PERSONAL_SHARE × min(n, FULL_SHARE_CLUSTERS) / FULL_SHARE_CLUSTERS */
    static double personalShare(long userClusterCount) {
        return MAX_PERSONAL_SHARE * Math.min(userClusterCount, FULL_SHARE_CLUSTERS) / FULL_SHARE_CLUSTERS;
    }

    /** 목록에 넣을 형식. type이 null이면 모두다. FeedType이 늘면 switch가 컴파일되지 않아 여기를 고치게 된다 */
    private static Set<FeedFormat> formatsOf(FeedType type) {
        if (type == null) {
            return EnumSet.allOf(FeedFormat.class);
        }
        return switch (type) {
            case LONG -> EnumSet.of(FeedFormat.LONG);
            case SHORT -> EnumSet.of(FeedFormat.SHORT);
        };
    }

    private List<FeedScore> findPersonal(Long viewerId, List<Long> preferenceClusterIds, Set<FeedFormat> formats,
                                         PersonalKey after, PageRequest fetch) {
        return after == null
                ? feedRepository.findPersonalFeedScores(viewerId, preferenceClusterIds, SHOWN, formats, Long.MAX_VALUE,
                        FeedRepository.FIRST_PAGE_PUBLISHED_AT, Long.MAX_VALUE, fetch)
                : feedRepository.findPersonalFeedScores(viewerId, preferenceClusterIds, SHOWN, formats, after.score(),
                        after.publishedAt(), after.id(), fetch);
    }

    /** excludeUserId가 null이면 빼는 피드가 없다(비로그인이거나 열린 회원 클러스터가 없음) */
    private List<Feed> findOpen(List<Long> preferenceClusterIds, Long excludeUserId, Set<FeedFormat> formats,
                                OpenKey after, PageRequest fetch) {
        Long exclude = excludeUserId == null ? FeedRepository.NO_USER : excludeUserId;
        return after == null
                ? feedRepository.findOpenFeeds(preferenceClusterIds, exclude, SHOWN, formats,
                        FeedRepository.FIRST_PAGE_PUBLISHED_AT, Long.MAX_VALUE, fetch)
                : feedRepository.findOpenFeeds(preferenceClusterIds, exclude, SHOWN, formats, after.publishedAt(),
                        after.id(), fetch);
    }

    /**
     * 회원 취향(PreferenceQuestions)에서 고른 값과 이름이 글자 그대로 같은 클러스터.
     * 비로그인이거나 없으면 FeedRepository.NO_CLUSTERS다(쿼리의 IN 조건이 비지 않게)
     */
    private List<Long> preferenceClusterIds(Long viewerId) {
        if (viewerId == null) {
            return FeedRepository.NO_CLUSTERS;
        }
        List<String> values = memberService.findProfileValues(viewerId, PreferenceQuestions.CODES);
        List<Long> ids = values.isEmpty() ? List.of()
                : clusterRepository.findByNameIn(values).stream().map(Cluster::getId).toList();
        return ids.isEmpty() ? FeedRepository.NO_CLUSTERS : ids;
    }
}
