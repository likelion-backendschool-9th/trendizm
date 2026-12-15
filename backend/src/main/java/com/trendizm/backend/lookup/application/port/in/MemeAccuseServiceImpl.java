package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.dto.LookupCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupInterpretationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeAccuseServiceImpl implements MemeAccuseService {

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    private final MemeCommentRepository commentRepository;
    /** 호출 방향은 lookup → accuse만이다. accuse는 lookup을 부르지 않는다 */
    private final AccuseService accuseService;

    @Override
    @Transactional
    public LookupMemeAccusesResponse accuseMeme(CreateMemeAccuseCommand command) {
        Meme meme = memeRepository.findById(command.targetId())
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        return accuseService.accuseLookupMeme(
                toAccuseCommand(Meme.TABLE_NAME, meme.getId(), meme.getUserId(), null, command));
    }

    @Override
    @Transactional
    public LookupInterpretationAccusesResponse accuseInterpretation(CreateMemeAccuseCommand command) {
        MemeInterpretation interpretation = interpretationRepository.findById(command.targetId())
                .filter(this::isVisible)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        return accuseService.accuseLookupInterpretation(toAccuseCommand(MemeInterpretation.TABLE_NAME,
                interpretation.getId(), interpretation.getUserId(), interpretation.getText(), command));
    }

    @Override
    @Transactional
    public LookupCommentAccusesResponse accuseComment(CreateMemeAccuseCommand command) {
        MemeComment comment = commentRepository.findById(command.targetId())
                .filter(found -> !found.isDeleted())
                .filter(found -> interpretationRepository.findById(found.getInterpretationId())
                        .filter(this::isVisible)
                        .isPresent())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_COMMENT_NOT_FOUND));
        return accuseService.accuseLookupComment(toAccuseCommand(MemeComment.TABLE_NAME, comment.getId(),
                comment.getUserId(), comment.getContent(), command));
    }

    /** 의견이 공개이고, 그 의견이 달린 문서도 공개인지 */
    private boolean isVisible(MemeInterpretation interpretation) {
        return !interpretation.isHidden()
                && memeRepository.findById(interpretation.getMemeId()).filter(meme -> !meme.isHidden()).isPresent();
    }

    /**
     * 대상의 작성자를 신고받은 회원(targetUserId)으로 함께 넘긴다. 자기 글 신고 검사도 accuse가 이 값으로 한다.
     * content는 신고 당시의 글이다. 문서는 작성자가 고칠 수 없어 null로 넘긴다
     */
    private CreateAccuseCommand toAccuseCommand(String target, Long targetId, Long targetUserId, String content,
                                                CreateMemeAccuseCommand command) {
        return new CreateAccuseCommand(target, targetId, targetUserId,
                command.userId(), command.reason(), command.description(), content);
    }
}
