package com.trendizm.backend.activity.application.port;

import com.trendizm.backend.activity.application.dto.PopularSearch;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import java.util.List;

/**
 * 활동 기록과 인기 검색어(#194). 밈 검색·문서 보기 이벤트(lookup)를 받아 처리한다. 호출 방향은 activity → lookup만이다.
 * - 인기 검색어: 로그인·비로그인 모두 센다(Redis 집계, 개인 기록 없음)
 * - 활동 기록: 로그인 회원만 user_activity_logs에 남긴다(최근 본 밈 등)
 */
public interface ActivityService {

    /**
     * 검색창에서 검색했다. keyword는 정규화한 값이다.
     * 방문자(로그인 회원 id, 없으면 형식이 맞는 익명 방문자 id)가 있으면 인기 검색어에 세고, 로그인 회원이면 활동 기록도 남긴다
     */
    void recordSearch(String keyword, Long userId, String visitorId);

    /** 로그인 회원이 밈 문서를 봤다 */
    void recordMemeView(Long memeId, Long userId);

    /**
     * 인기 검색어 최대 5개. 최근 24시간 고유 방문자 수가 많은 순이고, 공개 문서가 있고 방문자가 3명 이상인 검색어만.
     * 그 전 24시간 순위와 비교한 변화가 들어간다. 5분 동안 같은 결과를 준다
     */
    List<PopularSearch> getPopularSearches();

    /** 최근 본 밈 최대 size개(최신순, 같은 문서는 한 번, 숨기거나 지운 문서는 뺀다) */
    List<MemeCardResponse> getRecentMemes(Long userId, int size);

    /** 회원의 활동 기록을 지운다(탈퇴 회원 익명화) */
    void deleteRecordsOf(Long userId);

    /** 보관 기간(90일)이 지난 활동 기록을 지우고 지운 수를 준다 */
    int deleteExpiredRecords();
}
