package com.trendizm.backend.save.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.save.application.dto.ItemSavedResponse;
import com.trendizm.backend.save.application.dto.LookupMemeSavedResponse;
import com.trendizm.backend.save.application.dto.RatingSavedResponse;
import com.trendizm.backend.save.application.dto.SavesMeCountResponse;
import com.trendizm.backend.save.application.dto.command.SavedContentQuery;
import com.trendizm.backend.save.application.dto.SavesMeResponse;

/**
 * 저장(찜) 유스케이스 (in 포트). 트렌드 아이템 질문 글·호불호 평점 콘텐츠·밈을 저장하고 내 저장 목록을 보여 준다.
 * 대상이 공개 글인지는 각 도메인의 in 포트로 확인한다(ItemService·RatingService·MemeService).
 */
public interface SaveService {

    /*
     * 저장 여부·저장·해제. 대상(URL)마다 응답이 달라 대상별로 나눈다.
     * - 저장 여부(get...Status): 로그인하지 않았으면(userId null) false다. 대상이 숨겨졌는지는 보지 않는다
     * - 저장(save...): 이미 저장했으면 아무것도 하지 않는다. 없거나 숨긴 글이면 SAVE_TARGET_NOT_FOUND
     * - 해제(unsave...): 저장하지 않았으면 아무것도 하지 않는다. 숨겨진 글도 해제할 수 있다
     */

    /** 질문 글 저장 여부 (/api/items/{targetId}/saved) */
    ItemSavedResponse getItemStatus(Long userId, Long targetId);

    /** 질문 글 저장 */
    ItemSavedResponse saveItem(Long userId, Long targetId);

    /** 질문 글 저장 해제 */
    ItemSavedResponse unsaveItem(Long userId, Long targetId);

    /** 평점 콘텐츠 저장 여부 (/api/ratings/{targetId}/saved) */
    RatingSavedResponse getRatingStatus(Long userId, Long targetId);

    /** 평점 콘텐츠 저장 */
    RatingSavedResponse saveRating(Long userId, Long targetId);

    /** 평점 콘텐츠 저장 해제 */
    RatingSavedResponse unsaveRating(Long userId, Long targetId);

    /** 밈 문서 저장 여부 (/api/lookup/memes/{targetId}/saved) */
    LookupMemeSavedResponse getMemeStatus(Long userId, Long targetId);

    /** 밈 문서 저장 */
    LookupMemeSavedResponse saveMeme(Long userId, Long targetId);

    /** 밈 문서 저장 해제 */
    LookupMemeSavedResponse unsaveMeme(Long userId, Long targetId);

    /** 내 저장 목록 (최근 저장한 순). 숨겨졌거나 지워진 대상은 available = false로 남는다 */
    PageResponse<SavesMeResponse> getMySaves(SavedContentQuery query);

    /** 내가 저장한 수. 목록과 같은 기준이라 숨겨지거나 지워진 대상도 센다 */
    SavesMeCountResponse countMine(Long userId);

    /** 회원의 저장 기록을 모두 지운다. 탈퇴 30일 뒤 익명화할 때 부른다(MemberAnonymizedEvent) */
    void deleteAllOf(Long userId);
}
