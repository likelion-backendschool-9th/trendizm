package com.trendizm.backend.activity.domain.enums;

/** 활동 종류. user_activity_logs.action에 이름 그대로 저장한다 */
public enum ActivityAction {
    /** 대상을 봤다(밈 문서 등) */
    VIEW,
    /** 대상의 링크를 눌렀다(피드·순위 화면이 붙을 때 쓴다) */
    CLICK,
    /** 검색했다. keyword에 검색어를 남긴다 */
    SEARCH
}
