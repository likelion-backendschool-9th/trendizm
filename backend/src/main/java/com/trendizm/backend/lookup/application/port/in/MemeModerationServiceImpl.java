package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeAccuseTargetResponse;
import com.trendizm.backend.lookup.application.event.MemeContentModeratedEvent;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentLikeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.ModerationReason;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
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
    public void deleteComment(Long commentId, String reason) {
        ModerationReason moderationReason = parseReason(reason);
        MemeComment comment = commentRepository.findByIdForUpdate(commentId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_COMMENT_NOT_FOUND));
        if (comment.isDeleted()) {
            // 작성자가 먼저 지운 댓글이다. 남은 신고만 닫고, 관리자가 지웠다는 알림은 보내지 않는다
            if (accuseService.closeOpenAccuses(MemeComment.TABLE_NAME, comment.getId(), "deleted") == 0) {
                throw new BusinessException(MemeErrorCode.MEME_COMMENT_NOT_FOUND);
            }
            return;
        }
        commentLikeRepository.deleteByCommentId(comment.getId());
        comment.markDeleted();
        accuseService.closeOpenAccuses(MemeComment.TABLE_NAME, comment.getId(), "deleted");
        Long memeId = interpretationRepository.findById(comment.getInterpretationId())
                .map(MemeInterpretation::getMemeId)
                .orElse(null);
        publishModerated(MemeComment.TABLE_NAME, comment.getId(), comment.getUserId(), memeId, "deleted",
                moderationReason);
    }

    /** 상태가 실제로 바뀌면 신뢰도 상위 의견이 달라질 수 있어서 MemeOpinionsChangedEvent를 발행한다 */
    @Override
    @Transactional
    public boolean changeInterpretationVisibility(Long interpretationId, boolean hidden, String reason) {
        ModerationReason moderationReason = hidden ? parseReason(reason) : null;
        // 작성자가 지운 의견은 숨김 해제로 되살릴 수 없다. 작성자·문서 id는 바뀌지 않는 값이라 잠그지 않고 읽는다
        MemeInterpretation interpretation = interpretationRepository.findById(interpretationId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        if (hidden) {
            // 신고를 먼저 닫는다(잠금 순서: 신고 → 대상, 자동 숨김과 같음)
            accuseService.closeOpenAccuses(MemeInterpretation.TABLE_NAME, interpretation.getId(), "hidden");
        }
        // 바뀌었는지는 위에서 읽은 값이 아니라 UPDATE 결과로 정한다. 신고 잠금을 기다리는 사이 다른 처리(자동 숨김 등)가
        // 먼저 숨겼으면 0행이라, 작성자 알림과 이벤트가 두 번 나가지 않는다(평점 후기와 같은 방식)
        boolean changed = interpretationRepository.changeStatus(interpretationId,
                hidden ? MemeInterpretationStatus.HIDDEN : MemeInterpretationStatus.PUBLIC) == 1;
        if (hidden && changed) {
            publishModerated(MemeInterpretation.TABLE_NAME, interpretation.getId(), interpretation.getUserId(),
                    interpretation.getMemeId(), "hidden", moderationReason);
        }
        if (changed) {
            eventPublisher.publishEvent(new MemeOpinionsChangedEvent(interpretation.getMemeId()));
        }
        return changed;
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
                // 신고를 먼저 닫는다. 다음 문서의 신고를 조회할 때 자동 flush로 앞 문서의 변경이 먼저 나가므로,
                // warn()을 앞에 두면 두 번째 문서부터 "문서 → 신고" 순서가 된다(잠금 순서: 신고 → 대상)
                accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "warned");
                meme.warn();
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
    public boolean changeMemeVisibility(Long memeId, boolean hidden, String reason) {
        ModerationReason moderationReason = hidden ? parseReason(reason) : null;
        if (hidden) {
            // 신고를 먼저 닫는다(잠금 순서: 신고 → 대상, 자동 숨김과 같음). 문서가 없으면 아래에서 예외로 롤백되어 신고는 그대로다
            accuseService.closeOpenAccuses(Meme.TABLE_NAME, memeId, "hidden");
        }
        // 신고를 닫은 뒤 문서를 잠가 읽어 최신 상태로 바뀌었는지 판단한다. 그사이 다른 처리(자동 숨김 등)가 먼저 숨겼으면
        // 바뀌지 않은 것으로 보고 작성자 알림·이벤트를 다시 내지 않는다(질문 글과 같은 방식).
        // 만든 사람이 지운 문서는 숨김 해제로 되살릴 수 없다
        Meme meme = memeRepository.findByIdForUpdate(memeId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        boolean changed = meme.isHidden() != hidden;
        if (hidden) {
            meme.hide();
            if (changed) {
                publishModerated(Meme.TABLE_NAME, meme.getId(), meme.getUserId(), meme.getId(), "hidden",
                        moderationReason);
            }
        } else {
            meme.show(memeRepository.existsByWordAndStatus(meme.getWord(), MemeStatus.WARNED));
        }
        if (changed) {
            eventPublisher.publishEvent(new MemeVisibilityChangedEvent(meme.getId()));
        }
        return changed;
    }

    @Override
    public List<MemeAccuseTargetResponse> getMemeTargets(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return List.of();
        }
        return memeRepository.findByIdIn(memeIds).stream()
                .map(meme -> new MemeAccuseTargetResponse(meme.getId(), meme.getUserId(), meme.getTitle(),
                        lower(meme.getStatus().name()), meme.getId(), meme.getWord(), meme.getSourceUrl(), null))
                .toList();
    }

    @Override
    public List<MemeAccuseTargetResponse> getInterpretationTargets(Collection<Long> interpretationIds) {
        if (interpretationIds.isEmpty()) {
            return List.of();
        }
        List<MemeInterpretation> interpretations = interpretationRepository.findByIdIn(interpretationIds);
        Map<Long, Meme> memes = memesById(interpretations.stream().map(MemeInterpretation::getMemeId).toList());
        return interpretations.stream()
                .map(interpretation -> {
                    Meme meme = memes.get(interpretation.getMemeId());
                    return new MemeAccuseTargetResponse(interpretation.getId(), interpretation.getUserId(),
                            interpretation.getText(), interpretation.isHidden() ? "hidden" : "public",
                            interpretation.getMemeId(), meme == null ? null : meme.getWord(),
                            meme == null ? null : meme.getSourceUrl(),
                            interpretation.isDeleted() ? null : interpretation.getUpdatedAt());
                })
                .toList();
    }

    /** 댓글 → 의견 → 문서 순으로 묶음 조회한다(쿼리 3번) */
    @Override
    public List<MemeAccuseTargetResponse> getCommentTargets(Collection<Long> commentIds) {
        if (commentIds.isEmpty()) {
            return List.of();
        }
        List<MemeComment> comments = commentRepository.findByIdIn(commentIds);
        Map<Long, MemeInterpretation> interpretations = comments.isEmpty() ? Map.of() : interpretationRepository
                .findByIdIn(comments.stream().map(MemeComment::getInterpretationId).distinct().toList())
                .stream().collect(Collectors.toMap(MemeInterpretation::getId, Function.identity()));
        Map<Long, Meme> memes = memesById(
                interpretations.values().stream().map(MemeInterpretation::getMemeId).toList());
        return comments.stream()
                .map(comment -> {
                    MemeInterpretation interpretation = interpretations.get(comment.getInterpretationId());
                    Meme meme = interpretation == null ? null : memes.get(interpretation.getMemeId());
                    return new MemeAccuseTargetResponse(comment.getId(), comment.getUserId(), comment.getContent(),
                            comment.isDeleted() ? "deleted" : "public", meme == null ? null : meme.getId(),
                            meme == null ? null : meme.getWord(), meme == null ? null : meme.getSourceUrl(),
                            comment.isDeleted() ? null : comment.getUpdatedAt());
                })
                .toList();
    }

    /** 사유는 대상을 찾기 전에 확인한다. 잘못된 요청이면 아무것도 바꾸지 않는다 */
    private static ModerationReason parseReason(String reason) {
        return ModerationReason.fromSlug(reason)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INVALID_MODERATION_REASON));
    }

    /** 작성자를 모르면(탈퇴 등) 알릴 사람이 없어 발행하지 않는다 */
    private void publishModerated(String target, Long targetId, Long authorId, Long memeId, String action,
                                  ModerationReason reason) {
        if (authorId == null) {
            return;
        }
        eventPublisher.publishEvent(new MemeContentModeratedEvent(target, targetId, authorId, memeId, action,
                reason.slug(), reason.getLabel()));
    }

    private Map<Long, Meme> memesById(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return Map.of();
        }
        return memeRepository.findByIdIn(memeIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Meme::getId, Function.identity()));
    }

    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
