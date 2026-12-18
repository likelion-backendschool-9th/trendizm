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
     * 추천 아이템 댓글은 viewerId가 그 아이템을 열람했거나 등록했고 아이템이 공개일 때만 넣는다.
     * viewerId가 0이면 비로그인으로 보고 아이템 댓글은 뺀다. 정렬은 pageable로 준다(최신순)
     */
    Page<ItemComment> findVisibleComments(Long questionId, Long viewerId, Pageable pageable);

    /** findVisibleComments와 같은 댓글을 공감 많은 순으로. 같으면 최신 댓글 먼저. pageable의 정렬은 쓰지 않는다 */
    Page<ItemComment> findVisibleCommentsOrderByLikes(Long questionId, Long viewerId, Pageable pageable);

    /**
     * 여러 댓글의 삭제되지 않은 대댓글을 오래된 순으로.
     * 추천 아이템 대댓글은 findVisibleComments와 같은 보는 사람 기준으로 거른다
     */
    List<ItemComment> findVisibleReplies(Collection<Long> parentIds, Long viewerId);

    /** 삭제되지 않은 댓글 수 (대댓글 포함). 관리자처럼 아이템 댓글을 가리지 않을 때 쓴다 */
    long countByQuestionIdAndDeletedAtIsNull(Long questionId);

    /**
     * 보는 사람이 볼 수 있는 삭제되지 않은 댓글 수 (대댓글 포함).
     * viewerId가 0이면 비로그인으로 보고 아이템 댓글은 세지 않는다
     */
    long countVisibleByQuestionId(Long questionId, Long viewerId);

    /** 질문 id별 삭제되지 않은 댓글 수 (대댓글 포함). 댓글이 없는 질문은 결과에 없다. 아이템 댓글도 모두 센다 */
    List<CountByKey> countGroupByQuestionId(Collection<Long> questionIds);

    /**
     * 질문 id별, 보는 사람이 볼 수 있는 삭제되지 않은 댓글 수 (대댓글 포함). 한 번에 센다.
     * 댓글이 없는 질문은 결과에 없다. viewerId가 0이면 아이템 댓글은 세지 않는다
     */
    List<CountByKey> countVisibleGroupByQuestionId(Collection<Long> questionIds, Long viewerId);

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
