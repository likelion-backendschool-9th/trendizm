package com.trendizm.backend.mypage.application.port;

import com.trendizm.backend.mypage.application.dto.MypageResponse;

/**
 * 마이페이지. 여러 도메인(포인트, 밈, 아이템)의 내 데이터를 모아 보여 주는 엔티티 없는 패키지다(admin과 같은 방식).
 * 다른 도메인은 in 포트로만 부른다
 */
public interface MypageService {

    /** 로그인한 회원의 활동 요약 */
    MypageResponse getSummary(Long userId);
}
