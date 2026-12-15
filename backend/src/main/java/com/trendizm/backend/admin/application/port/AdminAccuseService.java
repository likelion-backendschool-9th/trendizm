package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.admin.application.dto.AdminAccuseResponse;
import com.trendizm.backend.admin.application.dto.AdminAccusesResponse;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Collection;
import java.util.List;

/**
 * 관리자 신고 내역. 여러 도메인의 신고를 한 목록으로 모아 대상 내용을 붙인다.
 * type은 대상 종류 slug(memes, meme-interpretations, meme-comments, item-questions, item-recommendations,
 * item-comments, rating-reviews), status는 open(처리 대기)·closed(처리됨)다.
 */
public interface AdminAccuseService {

    /**
     * 신고 내역. types의 대상을 한 목록으로 준다. open은 대기 신고가 많은 순, closed는 최근 처리 순이다.
     * closed는 최근 days일 안에 처리된 대상만 준다(신고 이력 전체를 매번 집계하지 않으려고). open은 days를 쓰지 않는다.
     * types가 비었거나 잘못된 값이 있으면 ADMIN_INVALID_ACCUSE_TYPE, status가 잘못되면 ADMIN_INVALID_ACCUSE_STATUS
     */
    PageResponse<AdminAccusesResponse> getAccuses(Collection<String> types, String status, int days, int page, int size);

    /** 대상 하나의 신고(open이면 대기 신고, closed면 처리된 신고)를 오래된 순으로. 없으면 빈 목록 */
    List<AdminAccuseResponse> getAccuseDetails(String type, Long targetId, String status);

    /**
     * 신고 기각. 대상의 상태는 그대로 두고 처리 대기 신고만 닫는다. 그 뒤 들어오는 신고는 다시 0부터 센다.
     * 대기 신고가 없으면 ADMIN_ACCUSE_NOT_FOUND
     */
    void dismiss(String type, Long targetId);

    /** 신고 누적 자동 숨김 설정(#210). AccuseService.getAutoHideSetting과 같다 */
    AdminAccusesAutoHideResponse getAutoHideSetting();

    /** 자동 숨김을 켜고 끄고 기준 수(3~100)를 바꾼다. AccuseService.changeAutoHideSetting과 같다 */
    AdminAccusesAutoHideResponse changeAutoHideSetting(boolean enabled, int threshold);

    /**
     * 자동 숨김을 위반으로 확정한다. 그 대상의 AUTO_HIDDEN 신고를 HIDDEN으로 바꿔 조치 수에 넣는다.
     * 글은 다시 숨기지 않고 작성자에게 알림을 또 보내지 않는다. 글이 지금 숨김이 아니면(그사이 숨김을 풀었거나 지워짐)
     * ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN, 자동 숨김 신고가 없으면 ADMIN_ACCUSE_NOT_AUTO_HIDDEN
     */
    void confirmAutoHide(String type, Long targetId);
}
