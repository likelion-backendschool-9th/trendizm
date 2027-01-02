package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.Meme;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 문서 목록의 한 건. 문서 정보(LookupMemeResponse와 같은 값)에 공개 의견 수와 가장 많이 동의한 의견을 더한다.
 * 경고(warned) 문서도 내용은 그대로 준다. 가리는 것은 화면이 한다.
 *
 * @param topOpinion 동의가 가장 많은 공개 의견(같으면 최근 의견). 조회하는 사이 의견이 모두 숨겨지면 null
 */
public record LookupMemesResponse(
        Long id,
        String word,
        String sourceUrl,
        String sourceMobileUrl,
        String sourceSubforumName,
        String sourceSubforumUrl,
        String title,
        String thumbnail,
        boolean warned,
        LocalDateTime createdAt,
        long opinionCount,
        TopOpinion topOpinion
) {

    /**
     * 의견 하나와 작성자 닉네임, 댓글 수를 합친 값이라 엔티티 하나로 만들 수 없어서 서비스(MemeServiceImpl)가 만든다.
     *
     * @param content 의견 본문 전체. 화면이 줄 수를 정해 말줄임한다
     * @param examples 사용 예문. 없으면 빈 배열
     * @param commentCount 댓글 목록 API의 totalElements와 같은 수(대댓글은 세지 않는다)
     */
    public record TopOpinion(
            Long id,
            String meaning,
            String content,
            List<String> examples,
            String authorNickname,
            int agreeCount,
            long commentCount,
            LocalDateTime createdAt
    ) {

        public TopOpinion {
            examples = examples == null ? List.of() : List.copyOf(examples);
        }
    }

    /** 의견 정보는 서비스에서 채운다: from(meme).withOpinions(...) */
    public static LookupMemesResponse from(Meme meme) {
        return new LookupMemesResponse(meme.getId(), meme.getWord(), meme.getSourceUrl(), meme.getSourceMobileUrl(),
                meme.getSourceSubforumName(), meme.getSourceSubforumUrl(), meme.getTitle(),
                meme.getThumbnail(), meme.isWarned(), meme.getCreatedAt(), 0, null);
    }

    public LookupMemesResponse withOpinions(long opinionCount, TopOpinion topOpinion) {
        return new LookupMemesResponse(id, word, sourceUrl, sourceMobileUrl, sourceSubforumName, sourceSubforumUrl, title, thumbnail,
                warned, createdAt, opinionCount, topOpinion);
    }

    /** 단어로 찾기(GET /api/lookup/memes?q=) 결과의 문서 하나. 문서 조회(GET /api/lookup/memes/{memeId})와 같은 값이다 */
    public record Search(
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

        public static Search of(LookupMemeResponse value) {
            return new Search(value.id(), value.word(), value.sourceUrl(), value.sourceMobileUrl(), value.sourceSubforumName(),
                    value.sourceSubforumUrl(), value.title(), value.thumbnail(),
                    value.warned(), value.mine(), value.accusedByMe(), value.createdAt());
        }
    }
}
