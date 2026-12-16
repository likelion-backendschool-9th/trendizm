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

    /**
     * 추천 아이템 댓글은 아이템이 공개이고, viewerId가 그 아이템을 열람했거나 등록한 경우만 보인다.
     * viewerId가 0이면 어느 회원과도 맞지 않아 아이템 댓글은 빠진다. 질문 글 댓글(itemId가 없음)은 그대로다.
     */
    String VISIBLE_ITEM = """
              and (c.itemId is null
                   or exists (
                        select 1 from Item i
                        where i.id = c.itemId
                          and i.status = com.trendizm.backend.item.domain.enums.ItemStatus.PUBLIC
                          and (i.userId = :viewerId
                               or exists (
                                    select 1 from ItemUnlock u
                                    where u.itemId = i.id and u.userId = :viewerId))))
            """;

    /** 목록에 보일 댓글(대댓글 제외): 삭제되지 않았거나, 살아 있는 대댓글이 있는 삭제된 댓글. 아이템 댓글은 보는 사람 기준 */
    String VISIBLE_COMMENT = """
            c.questionId = :questionId and c.parentId is null
              and (c.deletedAt is null
                   or exists (select 1 from ItemComment r where r.parentId = c.id and r.deletedAt is null))
            """ + VISIBLE_ITEM;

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
    Page<ItemComment> findVisibleComments(@Param("questionId") Long questionId, @Param("viewerId") Long viewerId,
                                          Pageable pageable);

    @Override
    @Query(value = "select c from ItemComment c where " + VISIBLE_COMMENT + """
             order by (select count(l) from ItemCommentLike l where l.commentId = c.id) desc, c.id desc
            """,
            countQuery = "select count(c) from ItemComment c where " + VISIBLE_COMMENT)
    Page<ItemComment> findVisibleCommentsOrderByLikes(@Param("questionId") Long questionId,
                                                      @Param("viewerId") Long viewerId, Pageable pageable);

    @Override
    @Query("""
            select c from ItemComment c
            where c.parentId in :parentIds and c.deletedAt is null
            """ + VISIBLE_ITEM + """
            order by c.id asc
            """)
    List<ItemComment> findVisibleReplies(@Param("parentIds") Collection<Long> parentIds,
                                         @Param("viewerId") Long viewerId);

    @Override
    @Query("select count(c) from ItemComment c where c.questionId = :questionId and c.deletedAt is null" + VISIBLE_ITEM)
    long countVisibleByQuestionId(@Param("questionId") Long questionId, @Param("viewerId") Long viewerId);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(c.questionId, count(c))
            from ItemComment c
            where c.questionId in :questionIds and c.deletedAt is null
            """ + VISIBLE_ITEM + """
            group by c.questionId
            """)
    List<CountByKey> countVisibleGroupByQuestionId(@Param("questionIds") Collection<Long> questionIds,
                                                   @Param("viewerId") Long viewerId);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(c.userId, count(c))
            from ItemComment c
            where c.userId in :userIds and c.deletedAt is null
            group by c.userId
            """)
    List<CountByKey> countGroupByUserId(@Param("userIds") Collection<Long> userIds);
}
