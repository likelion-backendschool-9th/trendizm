package com.trendizm.backend.item.adapter.out.persistence;

import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.ItemCommentRepository;
import com.trendizm.backend.item.domain.entity.ItemComment;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemCommentRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemCommentRepository extends JpaRepository<ItemComment, Long>, ItemCommentRepository {

    /** 목록에 보일 댓글(대댓글 제외): 삭제되지 않았거나, 살아 있는 대댓글이 있는 삭제된 댓글 */
    String VISIBLE_COMMENT = """
            c.questionId = :questionId and c.parentId is null
              and (c.deletedAt is null
                   or exists (select 1 from ItemComment r where r.parentId = c.id and r.deletedAt is null))
            """;

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ItemComment c where c.id = :id")
    Optional<ItemComment> findByIdForUpdate(@Param("id") Long id);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(c.questionId, count(c))
            from ItemComment c
            where c.questionId in :questionIds and c.deletedAt is null
            group by c.questionId
            """)
    List<CountByKey> countGroupByQuestionId(@Param("questionIds") Collection<Long> questionIds);

    @Override
    @Query(value = "select c from ItemComment c where " + VISIBLE_COMMENT,
            countQuery = "select count(c) from ItemComment c where " + VISIBLE_COMMENT)
    Page<ItemComment> findVisibleComments(@Param("questionId") Long questionId, Pageable pageable);

    @Override
    @Query(value = "select c from ItemComment c where " + VISIBLE_COMMENT + """
             order by (select count(l) from ItemCommentLike l where l.commentId = c.id) desc, c.id desc
            """,
            countQuery = "select count(c) from ItemComment c where " + VISIBLE_COMMENT)
    Page<ItemComment> findVisibleCommentsOrderByLikes(@Param("questionId") Long questionId, Pageable pageable);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(c.userId, count(c))
            from ItemComment c
            where c.userId in :userIds and c.deletedAt is null
            group by c.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);
}
