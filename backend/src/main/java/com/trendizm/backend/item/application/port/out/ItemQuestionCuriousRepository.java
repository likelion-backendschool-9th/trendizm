package com.trendizm.backend.item.application.port.out;

/** 구현체는 adapter/out/persistence/JpaItemQuestionCuriousRepository (Spring Data가 자동 구현) */
public interface ItemQuestionCuriousRepository {

    /**
     * "나도 궁금해요"를 추가한다. 이미 있으면 아무것도 하지 않는다(동시에 눌러도 한 줄만 생긴다).
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long questionId, Long userId);

    /** @return 지운 행 수 */
    int deleteByQuestionIdAndUserId(Long questionId, Long userId);

    long countByQuestionId(Long questionId);

    boolean existsByQuestionIdAndUserId(Long questionId, Long userId);
}
