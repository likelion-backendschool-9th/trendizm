package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentLikeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeModerationServiceImpl implements MemeModerationService {

    private final MemeCommentRepository commentRepository;
    private final MemeCommentLikeRepository commentLikeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    /** 호출 방향은 lookup → accuse만이다 */
    private final AccuseService accuseService;
    private final ApplicationEventPublisher eventPublisher;

    /** 작성자 삭제(MemeCommentServiceImpl.deleteComment)처럼 댓글을 잠가서 읽어, 같은 댓글의 수정·좋아요와 겹치지 않게 한다 */
    @Override
    @Transactional
    public void deleteComment(Long commentId) {
        MemeComment comment = commentRepository.findByIdForUpdate(commentId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_COMMENT_NOT_FOUND));
        commentLikeRepository.deleteByCommentId(comment.getId());
        comment.markDeleted();
        accuseService.closeOpenAccuses(MemeComment.TABLE_NAME, comment.getId());
    }

    /** 상태가 실제로 바뀌면 신뢰도 상위 의견이 달라질 수 있어서 MemeOpinionsChangedEvent를 발행한다 */
    @Override
    @Transactional
    public void changeInterpretationVisibility(Long interpretationId, boolean hidden) {
        MemeInterpretation interpretation = interpretationRepository.findById(interpretationId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        boolean changed = interpretation.isHidden() != hidden;
        if (hidden) {
            interpretation.hide();
            accuseService.closeOpenAccuses(MemeInterpretation.TABLE_NAME, interpretation.getId());
        } else {
            interpretation.show();
        }
        if (changed) {
            eventPublisher.publishEvent(new MemeOpinionsChangedEvent(interpretation.getMemeId()));
        }
    }
}
