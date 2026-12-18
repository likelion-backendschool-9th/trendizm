package com.trendizm.backend.item.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * item_comments 테이블. 질문 글의 댓글과 대댓글.
 * parentId가 비어 있으면 댓글, 값이 있으면 그 댓글에 단 대댓글이다. 대댓글에는 다시 답글을 달 수 없다(한 단계만).
 * itemId가 있으면 그 추천 아이템에 단 댓글이고, 없으면 질문 글 댓글이다. 대댓글의 itemId는 부모 댓글을 따른다.
 * 지워도 행은 남기고 deletedAt만 채운다(논리 삭제, 신고 기록이 가리키는 대상을 남기려고). 목록에서는 삭제된 대댓글을 빼고,
 * 삭제된 댓글은 살아 있는 대댓글이 있을 때만 "삭제된 댓글"로 남긴다. 댓글 수에도 세지 않는다.
 */
@Entity
@Table(name = ItemComment.TABLE_NAME, indexes = {
        @Index(columnList = "question_id, parent_id"),
        @Index(columnList = "parent_id"),
        // 회원별 댓글 수(관리자 회원 관리)
        @Index(columnList = "user_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ItemComment extends BaseTimeEntity {

    /** 테이블 이름. 신고(accuses.target)에 댓글·대댓글 대상으로 저장한다 */
    public static final String TABLE_NAME = "item_comments";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long questionId;

    private Long parentId;

    /** 추천 아이템 댓글이면 그 아이템 id. 질문 글 댓글이면 null */
    private Long itemId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 500)
    private String content;

    /** 작성자나 관리자가 지운 시각. 지우지 않았으면 null */
    private LocalDateTime deletedAt;

    private ItemComment(Long questionId, Long parentId, Long itemId, Long userId, String content) {
        this.questionId = Objects.requireNonNull(questionId, "questionId");
        this.parentId = parentId;
        this.itemId = itemId;
        this.userId = Objects.requireNonNull(userId, "userId");
        this.content = Objects.requireNonNull(content, "content");
    }

    /**
     * parentId가 null이면 댓글, 아니면 대댓글.
     * itemId가 null이면 질문 글 댓글, 값이 있으면 그 추천 아이템 댓글이다. 대댓글은 부모가 가리키는 아이템을 넘긴다.
     */
    public static ItemComment create(Long questionId, Long parentId, Long itemId, Long userId, String content) {
        return new ItemComment(questionId, parentId, itemId, userId, content);
    }

    public boolean isReply() {
        return parentId != null;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isWrittenBy(Long userId) {
        return this.userId.equals(userId);
    }

    /** 내용을 바꾼다. 변경 감지로 저장된다 */
    public void edit(String content) {
        this.content = Objects.requireNonNull(content, "content");
    }

    /** 댓글을 지운다(행은 남긴다). 내용은 응답에 내보내지 않는다. 이미 지웠으면 처음 지운 시각을 그대로 둔다 */
    public void markDeleted(LocalDateTime now) {
        if (!isDeleted()) {
            this.deletedAt = Objects.requireNonNull(now, "now");
        }
    }
}
