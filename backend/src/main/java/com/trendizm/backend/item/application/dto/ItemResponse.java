package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemQuestion;
import java.time.LocalDateTime;

/**
 * 질문 글 상세. mine은 보는 사람이 작성자인지(화면의 ⋯ 메뉴: 수정·삭제 / 신고·차단)다. 로그인하지 않았으면 false.
 * accusedByMe는 보는 사람이 이 글을 이미 신고했는지다(처리된 신고 포함). 로그인하지 않았으면 false.
 * conditions는 질문자가 찾는 조건이다(적지 않은 칸은 null). solved는 질문자가 해결됐다고 표시했는지다.
 * authorBlocked는 보는 사람이 이 글의 작성자를 차단했는지다(화면은 "차단한 회원의 글"로 가리고 그래도 볼 수 있게 한다).
 * curiousCount는 "나도 궁금해요" 수, curiousByMe는 보는 사람이 눌렀는지다. 로그인하지 않았으면 false.
 * 작성자 닉네임과 개수는 서비스에서 채운다: from(question).withAuthor(...).withCounts(...).withMine(...).withAccusedByMe(...).withCurious(...)
 */
public record ItemResponse(
        Long id,
        ItemCategoryResponse category,
        ItemCategoryResponse subcategory,
        String title,
        String content,
        String authorNickname,
        boolean mine,
        boolean accusedByMe,
        long commentCount,
        long recommendationCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        int viewCount,
        ItemQuestionConditionsResponse conditions,
        boolean solved,
        long curiousCount,
        boolean curiousByMe,
        boolean authorBlocked
) {

    public static ItemResponse from(ItemQuestion question) {
        return new ItemResponse(
                question.getId(),
                ItemCategoryResponse.of(question.getCategory()),
                ItemCategoryResponse.of(question.getSubcategory()),
                question.getTitle(),
                question.getContent(),
                null,
                false,
                false,
                0,
                0,
                question.getCreatedAt(),
                question.getUpdatedAt(),
                question.getViewCount(),
                ItemQuestionConditionsResponse.from(question),
                question.isSolved(),
                0,
                false,
                false);
    }

    public ItemResponse withAuthor(String authorNickname) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount, curiousByMe, authorBlocked);
    }

    public ItemResponse withMine(boolean mine) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount, curiousByMe, authorBlocked);
    }

    public ItemResponse withCounts(long commentCount, long recommendationCount) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount, curiousByMe, authorBlocked);
    }

    public ItemResponse withAccusedByMe(boolean accusedByMe) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount, curiousByMe, authorBlocked);
    }

    public ItemResponse withCurious(long curiousCount, boolean curiousByMe) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount, curiousByMe, authorBlocked);
    }

    public ItemResponse withAuthorBlocked(boolean authorBlocked) {
        return new ItemResponse(id, category, subcategory, title, content, authorNickname, mine, accusedByMe,
                commentCount, recommendationCount, createdAt, updatedAt, viewCount, conditions, solved, curiousCount,
                curiousByMe, authorBlocked);
    }
}
