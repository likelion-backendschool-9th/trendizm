package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.accuse.application.dto.LookupCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupInterpretationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;

/**
 * 밈 문서·의견·댓글 신고. 대상을 확인한 뒤 신고 저장은 accuse 도메인(AccuseService)에 맡긴다.
 * 자기 글·사유·내용 검사와 중복 신고(ACCUSE_OWN_TARGET, ACCUSE_ALREADY_EXISTS 등)는 AccuseService의 규칙을 따른다
 */
public interface MemeAccuseService {

    /** 공개 문서를 신고한다. 문서가 없거나 숨김이면 MEME_NOT_FOUND. 문서를 처음 만든 회원(memes.user_id)은 신고할 수 없다 */
    LookupMemeAccusesResponse accuseMeme(CreateMemeAccuseCommand command);

    /** 공개 의견을 신고한다. 의견이 없거나 숨김이거나 그 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND. 의견 작성자는 신고할 수 없다 */
    LookupInterpretationAccusesResponse accuseInterpretation(CreateMemeAccuseCommand command);

    /**
     * 댓글·대댓글을 신고한다. 댓글이 없거나 삭제됐거나, 그 의견·문서가 숨김이면 MEME_COMMENT_NOT_FOUND.
     * 댓글 작성자는 신고할 수 없다
     */
    LookupCommentAccusesResponse accuseComment(CreateMemeAccuseCommand command);
}
