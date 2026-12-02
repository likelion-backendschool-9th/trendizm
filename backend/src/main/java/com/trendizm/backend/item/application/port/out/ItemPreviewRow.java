package com.trendizm.backend.item.application.port.out;

/**
 * 질문 목록의 추천 아이템 미리보기 한 줄 (ItemRepository.findTopPreviews 결과).
 * 미리보기에 쓰는 칼럼만 담는다. 설명·태그·이미지 같은 큰 칼럼은 읽지 않는다.
 * 네이티브 쿼리 결과를 받는 인터페이스 프로젝션이라, 쿼리의 별칭이 메서드 이름(get 뒤)과 같아야 한다.
 */
public interface ItemPreviewRow {

    Long getId();

    Long getQuestionId();

    String getTargetAgeGroup();

    String getTargetGender();

    /** ItemAdDisclosure 이름 그대로 (예: SELF_PAID) */
    String getAdDisclosure();

    Long getLikeCount();
}
