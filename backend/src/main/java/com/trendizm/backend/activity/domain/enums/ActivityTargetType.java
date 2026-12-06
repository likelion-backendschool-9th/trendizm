package com.trendizm.backend.activity.domain.enums;

/** 활동 대상 종류. user_activity_logs.target_type에 이름 그대로 저장한다. 밈 검색은 SEARCH + MEME */
public enum ActivityTargetType {
    /** 트렌드 피드(피드 화면이 붙을 때 기록한다, #12) */
    FEED,
    MEME,
    /** 트렌드 순위(순위 화면이 붙을 때 기록한다) */
    TREND_RANKING
}
