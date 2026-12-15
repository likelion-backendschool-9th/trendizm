package com.trendizm.backend.item.application.port.out;

import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.domain.entity.ItemComment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaItemCommentRepository (Spring Data가 자동 구현) */
public interface ItemCommentRepository {

    ItemComment save(ItemComment comment);

    /** 수정한 댓글을 바로 반영한다(응답에 새 updated_at을 담으려고) */
    void flush();

    Optional<ItemComment> findById(Long id);

    /** 댓글을 잠가서 읽는다. 수정·삭제·공감·답글이 같은 댓글에서 겹치면 차례로 처리된다 */
    Optional<ItemComment> findByIdForUpdate(Long id);

    /** 관리자 신고 목록에 붙일 댓글·대댓글. 삭제된 댓글도 준다 */
    List<ItemComment> findByIdIn(Collection<Long> ids);

    /**
     * 목록에 보일 댓글(대댓글 제외): 삭제되지 않은 댓글과, 살아 있는 대댓글이 있는 삭제된 댓글.
     * 정렬은 pageable로 준다(최신순)
     */
    Page<ItemComment> findVisibleComments(Long questionId, Pageable pageable);

    /** findVisibleComments와 같은 댓글을 공감 많은 순으로. 같으면 최신 댓글 먼저. pageable의 정렬은 쓰지 않는다 */
    Page<ItemComment> findVisibleCommentsOrderByLikes(Long questionId, Pageable pageable);

    /** 여러 댓글의 삭제되지 않은 대댓글을 오래된 순으로 */
    List<ItemComment> findByParentIdInAndDeletedAtIsNullOrderByIdAsc(Collection<Long> parentIds);

    /** 삭제되지 않은 댓글 수 (대댓글 포함) */
    long countByQuestionIdAndDeletedAtIsNull(Long questionId);

    /** 질문 id별 삭제되지 않은 댓글 수 (대댓글 포함). 댓글이 없는 질문은 결과에 없다 */
    List<CountByKey> countGroupByQuestionId(Collection<Long> questionIds);

    /** 작성자 id별 댓글 수(대댓글 포함, 삭제한 댓글 제외). 하나도 없는 회원은 결과에 없다 */
    List<CountByKey> countGroupByUserId(Collection<Long> userIds);

    /** 회원이 쓴 댓글 수(대댓글 포함, 삭제한 댓글 제외). 마이페이지 활동 요약. INDEX(user_id)로 센다 */
    long countByUserIdAndDeletedAtIsNull(Long userId);

    /**
     * 회원이 쓴 댓글·대댓글(삭제한 것 제외). 정렬은 pageable로 준다.
     * 개수는 countGroupByUserId와 같은 조건이다
     */
    Page<ItemComment> findByUserIdAndDeletedAtIsNull(Long userId, Pageable pageable);
}
