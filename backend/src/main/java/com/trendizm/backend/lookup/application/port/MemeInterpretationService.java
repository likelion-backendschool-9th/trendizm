package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationVoteResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.AddMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.VoteMemeInterpretationCommand;

/** 밈 의견 작성·조회·투표 */
public interface MemeInterpretationService {

    /**
     * 단어·출처로 의견을 쓴다. 같은 단어·출처의 문서가 없으면 이 의견과 함께 문서를 만든다(한 트랜잭션).
     * 문서는 상태와 관계없이 먼저 찾고, 숨김 상태면 MEME_NOT_FOUND. 만든 사람이 지운 문서면 새로 만든 문서처럼 되살린다.
     * 정규화한 단어가 비면 MEME_WORD_BLANK, 단어·주소가 칼럼 길이를 넘으면 MEME_WORD_TOO_LONG·MEME_SOURCE_URL_TOO_LONG.
     * 외부에 접속하지 않고 같은 단어·출처 잠금도 잡지 않는다. 주소 정리와 잠금은 MemeCreateService가 한다(그쪽을 거쳐 부른다)
     */
    LookupInterpretationsResponse createInterpretation(CreateMemeInterpretationCommand command);

    /** 이미 있는 문서에 의견을 쓴다. 문서가 없거나 숨김이면 MEME_NOT_FOUND */
    LookupMemeInterpretationsResponse addInterpretation(AddMemeInterpretationCommand command);

    /**
     * 공개 문서의 의견 목록. 정렬은 MemeInterpretationSort. 문서가 없거나 숨김이면 MEME_NOT_FOUND.
     * viewerId는 로그인한 사용자 id(myVote 표시용)이고 비로그인이면 null
     */
    PageResponse<LookupMemeInterpretationsResponse> getInterpretations(
            Long memeId, Long viewerId, MemeInterpretationSort sort, int page, int size);

    /**
     * 의견 하나 (의견 상세 화면·알림 이동용). 의견이 없거나 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND.
     * viewerId는 로그인한 사용자 id(myVote 표시용)이고 비로그인이면 null
     */
    LookupInterpretationResponse getInterpretation(Long interpretationId, Long viewerId);

    /**
     * 내 의견을 고친다. 투표와 댓글은 그대로 둔다. 의견이 없거나 숨김이면 MEME_INTERPRETATION_NOT_FOUND,
     * 다른 사람의 의견이면 MEME_INTERPRETATION_FORBIDDEN
     */
    LookupInterpretationResponse updateInterpretation(UpdateMemeInterpretationCommand command);

    /**
     * 내 의견을 지운다(논리 삭제). 문서의 마지막 의견이면 문서도 함께 지운다.
     * 다른 사람의 투표·댓글이나 신고가 있거나, 신고된 문서의 마지막 의견이면 MEME_INTERPRETATION_NOT_DELETABLE.
     * 의견이 없거나 숨김이면 MEME_INTERPRETATION_NOT_FOUND, 다른 사람의 의견이면 MEME_INTERPRETATION_FORBIDDEN
     */
    void deleteInterpretation(Long interpretationId, Long userId);

    /**
     * 내가 만든 문서를 내 의견과 함께 지운다(논리 삭제).
     * 다른 사람의 의견이 있거나, 내 의견에 다른 사람의 반응이 있거나, 문서가 신고됐으면 MEME_NOT_DELETABLE.
     * 문서가 없거나 숨김이면 MEME_NOT_FOUND, 다른 사람이 만든 문서면 MEME_FORBIDDEN
     */
    void deleteMeme(Long memeId, Long userId);

    /**
     * 의견에 투표한다. 처음이면 저장하고, 다른 쪽에 투표해 두었으면 바꾸고, 같은 쪽이면 바뀌는 것이 없다.
     * 자기 의견에도 투표할 수 있다. 의견이 없거나 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND.
     * 결과의 수와 myVote는 처리 후 DB에서 읽은 값이다
     */
    LookupInterpretationVoteResponse vote(VoteMemeInterpretationCommand command);

    /**
     * 투표를 취소한다. 투표하지 않았으면 바뀌는 것이 없다. 의견이 없거나 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND.
     * 결과의 수와 myVote는 처리 후 DB에서 읽은 값이다
     */
    LookupInterpretationVoteResponse cancelVote(Long interpretationId, Long userId);
}
