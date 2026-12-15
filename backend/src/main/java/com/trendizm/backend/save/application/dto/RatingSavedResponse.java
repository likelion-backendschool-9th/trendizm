package com.trendizm.backend.save.application.dto;

/**
 * 평점 콘텐츠 저장 여부(/api/ratings/{targetId}/saved).
 * 저장 여부 조회·저장·해제가 모두 이 모양으로 돌려준다(화면이 버튼 상태를 바로 바꾼다)
 */
public record RatingSavedResponse(boolean saved) {
}
