package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeActivityCountsResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStatsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummaryResponse;
import com.trendizm.backend.lookup.application.dto.MemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.dto.MemeMemberActivityResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 관리자용 밈 문서 조회. 관리자 API(admin 패키지)가 부른다. 숨김·경고는 MemeModerationService */
public interface MemeAdminService {

    /**
     * 문서 목록을 최신순으로. 사용자용 MemeService와 달리 숨긴 문서도 준다.
     * status는 all(전체), visible(공개 중: 경고 문서 포함), hidden(숨김)이고 그 밖의 값이면 MEME_INVALID_STATUS_FILTER.
     * keyword가 단어나 출처 주소에 들어간 문서만 준다. 비었으면(보이지 않는 문자만 있는 경우 포함) 거르지 않는다.
     * 단어는 저장할 때와 같이 정규화해서 찾고, 출처 주소도 정규화해서 공유 링크(예: youtu.be)로도 찾을 수 있다.
     * https://는 빼고 보내도 된다
     */
    PageResponse<MemeAdminSummaryResponse> getMemes(String status, String keyword, int page, int size);

    /**
     * ids 중 지우지 않은 문서(숨김 포함)만 최신순으로. keyword는 getMemes와 같이 거른다.
     * 관리자 "AI 확인 필요" 탭처럼 고를 문서 id를 다른 도메인이 먼저 정할 때 쓴다. ids는 많지 않다고 보고 한 번에 읽어 메모리에서 나눈다
     */
    PageResponse<MemeAdminSummaryResponse> getMemesIn(Collection<Long> ids, String keyword, int page, int size);

    MemeAdminStatsResponse getStats();

    /** 회원별 활동 수(관리자 회원 관리). 받은 회원 id는 활동이 없어도 모두 결과에 있다 */
    Map<Long, MemeActivityCountsResponse> getActivityCounts(Collection<Long> memberIds);

    /**
     * 출처 제목을 바꾼다. 앞뒤 공백은 지우고, 비우거나 보이지 않는 글자만 있으면 null. 단어와 출처 주소는 바꾸지 않는다.
     * 숨긴 문서와 경고 문서도 된다. 지운 문서나 없는 문서는 MEME_NOT_FOUND.
     */
    MemeAdminSummaryResponse changeTitle(Long memeId, String title);

    /**
     * 썸네일을 비운다. 파일은 커밋된 뒤에 지운다. 이미 없으면 그대로 둔다.
     * 숨긴 문서와 경고 문서도 된다. 지운 문서나 없는 문서는 MEME_NOT_FOUND.
     */
    MemeAdminSummaryResponse removeThumbnail(Long memeId);

    /**
     * 출처에서 썸네일을 다시 받아 요청이 끝날 때까지 기다린다.
     * 받았으면 새 파일로 바꾸고 예전 파일은 커밋된 뒤에 지운다. 못 받았으면 예전 파일을 두고 found는 false.
     * 받는 사이 문서가 지워졌으면 새 파일을 지우고 MEME_NOT_FOUND.
     */
    MemeThumbnailRefreshResponse refreshThumbnail(Long memeId);

    /**
     * 문서의 의견. 작성자가 지운 의견은 빼고 관리자가 숨긴 의견은 넣는다. 신뢰도순으로 최대 50개.
     * 관리자가 숨긴 문서도 준다. 없거나 작성자가 지운 문서는 MEME_NOT_FOUND.
     * aiReviewed는 공개 의견 중 신뢰도 상위 3개(MemeEmbeddingServiceImpl.TOP_OPINIONS)만 true. 숨긴 의견은 false.
     */
    List<AdminMemeInterpretationsResponse> getInterpretations(Long memeId);

    /**
     * 회원이 쓴 밈 의견. 최근 순(작성 시각, 같으면 id 내림차순). 숨긴 의견은 넣고 지운 의견은 뺀다.
     * 대상 이름(밈 단어)은 그 페이지를 한 번에 읽는다
     */
    PageResponse<MemeMemberActivityResponse> getMemberOpinions(Long memberId, int page, int size);

    /**
     * 회원이 쓴 밈 댓글·대댓글. 최근 순(작성 시각, 같으면 id 내림차순). 지운 댓글은 뺀다.
     * 대상 이름(밈 단어)은 그 페이지를 한 번에 읽는다
     */
    PageResponse<MemeMemberActivityResponse> getMemberComments(Long memberId, int page, int size);
}
