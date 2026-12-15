package com.trendizm.backend.activity.application.port;

import com.trendizm.backend.activity.application.dto.ActivityPopularSearchesResponse;
import com.trendizm.backend.lookup.application.dto.ActivityMeRecentMemesResponse;
import java.util.List;

/**
 * 활동 기록과 인기 검색어(#194). 밈 검색·문서 보기 이벤트(lookup)를 받아 처리한다. 호출 방향은 activity → lookup만이다.
 * - 인기 검색어: 로그인·비로그인 모두 센다(Redis 집계, 개인 기록 없음)
 * - 활동 기록: 로그인 회원의 문서 보기만 user_activity_logs에 남긴다(최근 본 밈). 검색어는 쓰는 기능이 생길 때 남긴다
 */
public interface ActivityService {

    /**
     * 검색창에서 검색했다. keyword는 정규화한 값이다.
     * 방문자(로그인 회원 id, 없으면 사용자 IP(clientIp, X-Real-IP 원래 값))가 있으면 인기 검색어에 센다. IP가 아니면 세지 않는다
     */
    void recordSearch(String keyword, Long userId, String clientIp);

    /** 로그인 회원이 밈 문서를 봤다 */
    void recordMemeView(Long memeId, Long userId);

    /**
     * 인기 검색어 최대 5개. 최근 24시간 고유 방문자 수가 많은 순이고, 공개 문서가 있고(경고 단어 제외) 방문자가 3명 이상인 검색어만.
     * 그 전 24시간 순위와 비교한 변화가 들어간다. 5분 동안 같은 결과를 준다.
     * 집계를 읽지 못하면 직전 결과(없으면 빈 목록)를 주고 30초 뒤 다시 읽어 본다
     */
    List<ActivityPopularSearchesResponse> getPopularSearches();

    /** 최근 본 밈 최대 size개(최신순, 같은 문서는 한 번, 숨기거나 지운 문서는 뺀다) */
    List<ActivityMeRecentMemesResponse> getRecentMemes(Long userId, int size);

    /** 회원의 활동 기록을 지운다(탈퇴 회원 익명화. 익명화와 같은 트랜잭션에서 부른다) */
    void deleteRecordsOf(Long userId);

    /** 보관 기간(90일)이 지난 활동 기록을 지우고 지운 수를 준다 */
    int deleteExpiredRecords();
}
