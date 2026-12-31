package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.Meme;
import java.time.LocalDateTime;

/**
 * 밈 문서. 제목·썸네일·게시판은 없으면 null.
 * sourceUrl은 PC에서, sourceMobileUrl은 모바일에서 열 출처 주소다. 화면이 기기에 맞춰 고른다. 커뮤니티 글이 아니면 둘이 같다.
 * thumbnail은 저장한 이미지 파일명이다. 화면은 GET /api/lookup/memes/thumbnails/{thumbnail}로 불러오고, null이면 대체 이미지를 보여 준다.
 * 문서를 만든 직후에는 아직 null일 수 있다(썸네일·게시판은 커밋 뒤 따로 저장한다).
 * warned는 관리자가 비윤리적인 단어로 경고를 걸었는지다. 화면은 본문 위에 안내를 띄우고 썸네일을 흐리게 한다.
 * 경고 문서도 내용은 그대로 준다(서버는 확인 여부를 검사하지 않는다). 상태 문자열은 내보내지 않는다.
 * mine은 보는 사람이 문서를 처음 만든 회원인지, accusedByMe는 이미 신고했는지다(처리된 신고 포함). 로그인하지 않았으면 false.
 */
public record LookupMemeResponse(
        Long id,
        String word,
        String sourceUrl,
        String sourceMobileUrl,
        String sourceSubforumName,
        String sourceSubforumUrl,
        String title,
        String thumbnail,
        boolean warned,
        boolean mine,
        boolean accusedByMe,
        LocalDateTime createdAt
) {

    public static LookupMemeResponse from(Meme meme) {
        return new LookupMemeResponse(
                meme.getId(),
                meme.getWord(),
                meme.getSourceUrl(),
                meme.getSourceMobileUrl(),
                meme.getSourceSubforumName(),
                meme.getSourceSubforumUrl(),
                meme.getTitle(),
                meme.getThumbnail(),
                meme.isWarned(),
                false,
                false,
                meme.getCreatedAt());
    }

    public LookupMemeResponse withViewer(boolean mine, boolean accusedByMe) {
        return new LookupMemeResponse(id, word, sourceUrl, sourceMobileUrl, sourceSubforumName, sourceSubforumUrl, title, thumbnail,
                warned, mine, accusedByMe, createdAt);
    }
}
