package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentLikeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import java.util.List;
import java.util.Locale;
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
    private final MemeRepository memeRepository;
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

    /** 변경 감지로 저장한다. 같은 단어 문서 수는 출처 수만큼이라 많지 않다 */
    @Override
    @Transactional
    public void changeWordStatus(String word, String status) {
        boolean warn = switch (status == null ? "" : status.strip().toLowerCase(Locale.ROOT)) {
            case "warned" -> true;
            case "public" -> false;
            default -> throw new BusinessException(MemeErrorCode.MEME_INVALID_WORD_STATUS);
        };
        List<Meme> memes = memeRepository.findByWord(Meme.normalizeWord(word));
        if (memes.isEmpty()) {
            throw new BusinessException(MemeErrorCode.MEME_NOT_FOUND);
        }
        for (Meme meme : memes) {
            if (warn) {
                meme.warn();
                accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId());
            } else {
                meme.unwarn();
            }
        }
    }

    /**
     * 숨김 해제 때 단어 경고를 이어받는다. 그 단어의 문서가 모두 숨김이었다면 경고 정보가 남아 있지 않아 공개로 돌아간다
     * (그때는 관리자가 경고를 다시 건다)
     */
    @Override
    @Transactional
    public void changeMemeVisibility(Long memeId, boolean hidden) {
        Meme meme = memeRepository.findById(memeId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        if (hidden) {
            meme.hide();
            accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId());
        } else {
            meme.show(memeRepository.existsByWordAndStatus(meme.getWord(), MemeStatus.WARNED));
        }
    }
}
