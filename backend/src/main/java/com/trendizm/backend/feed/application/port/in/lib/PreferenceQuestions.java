package com.trendizm.backend.feed.application.port.in.lib;

import java.util.List;

/**
 * 피드가 쓰는 회원 취향 질문(사용자화 정보 질문 code, db/further-questions.sql). 연령대·성별·MBTI·직업·플랫폼·형식은 쓰지 않는다.
 * - 이 질문들의 선택지 이름을 클러스터 초기값으로 넣는다(db/feed-clusters.sql. 같은 code를 쓴다)
 * - 로그인 회원이 여기서 고른 값과 이름이 같은 클러스터의 피드는 공개 클러스터의 피드와 함께 공개 목록에 나온다(FeedServiceImpl)
 */
public final class PreferenceQuestions {

    public static final List<String> CODES = List.of("hobbies", "interests", "genres", "productCategories");

    private PreferenceQuestions() {
    }
}
