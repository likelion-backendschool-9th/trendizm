package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;

/**
 * 단어·출처로 의견 쓰기의 입구(POST /api/lookup/interpretations). 출처 주소를 정리하고 같은 단어·출처 잠금을 잡은 뒤
 * MemeInterpretationService에 넘긴다. 외부 접속(최대 수 초)과 잠금 대기 중에 DB 연결을 잡지 않게, 트랜잭션을 여는
 * MemeInterpretationService와 빈을 나눴다.
 */
public interface MemeCreateService {

    /**
     * 출처 주소가 규칙이 있는 커뮤니티 글 주소가 아니면 한 번 요청해 본다. 3xx 응답의 Location이 커뮤니티 글 주소면 그 주소로 바꿔 쓴다.
     * 리다이렉트는 따라가지 않는다. 영상·SNS 사이트(MemeSite) 주소는 요청하지 않는다.
     * 같은 단어·출처로 다른 요청이 문서를 만드는 중이면 그 커밋을 기다리고, 기다려도 차례가 오지 않으면 MEME_SOURCE_BUSY.
     * 그 밖의 결과와 실패는 MemeInterpretationService.createInterpretation과 같다
     */
    LookupInterpretationsResponse createInterpretation(CreateMemeInterpretationCommand command);
}
