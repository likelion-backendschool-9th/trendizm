package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummary;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAccuseSummary;
import com.trendizm.backend.lookup.application.dto.MemeContentModeratedEvent;
import com.trendizm.backend.lookup.application.dto.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.dto.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentLikeRepository;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeAccuseType;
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
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_COMMENT_NOT_FOUND));
        commentLikeRepository.deleteByCommentId(comment.getId());
        comment.markDeleted();
        accuseService.closeOpenAccuses(MemeComment.TABLE_NAME, comment.getId());
        Long memeId = interpretationRepository.findById(comment.getInterpretationId())
                .map(MemeInterpretation::getMemeId)
                .orElse(null);
        publishModerated(MemeComment.TABLE_NAME, comment.getId(), comment.getUserId(), memeId, "deleted",
                moderationReason);
    }

    /** 상태가 실제로 바뀌면 신뢰도 상위 의견이 달라질 수 있어서 MemeOpinionsChangedEvent를 발행한다 */
    @Override
    @Transactional
    public void changeInterpretationVisibility(Long interpretationId, boolean hidden, String reason) {
        ModerationReason moderationReason = hidden ? parseReason(reason) : null;
        MemeInterpretation interpretation = interpretationRepository.findById(interpretationId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        boolean changed = interpretation.isHidden() != hidden;
        if (hidden) {
            interpretation.hide();
            accuseService.closeOpenAccuses(MemeInterpretation.TABLE_NAME, interpretation.getId());
            if (changed) {
                publishModerated(MemeInterpretation.TABLE_NAME, interpretation.getId(), interpretation.getUserId(),
                        interpretation.getMemeId(), "hidden", moderationReason);
            }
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
    public void changeMemeVisibility(Long memeId, boolean hidden, String reason) {
        ModerationReason moderationReason = hidden ? parseReason(reason) : null;
        Meme meme = memeRepository.findById(memeId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        boolean changed = meme.isHidden() != hidden;
        if (hidden) {
            meme.hide();
            accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId());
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
    }

    @Override
    public PageResponse<MemeAccuseSummary> getAccusedTargets(String type, int page, int size) {
        MemeAccuseType accuseType = parseType(type);
        PageResponse<AccuseTargetSummary> summaries =
                accuseService.getOpenAccuseSummaries(accuseType.tableName(), page, size);
        List<Long> targetIds = summaries.content().stream().map(AccuseTargetSummary::targetId).toList();
        Map<Long, TargetInfo> infos = targetIds.isEmpty() ? Map.of() : loadTargetInfos(accuseType, targetIds);
        List<MemeAccuseSummary> content = summaries.content().stream()
                .map(summary -> toSummary(accuseType, summary, infos.get(summary.targetId())))
                .toList();
        return new PageResponse<>(content, summaries.page(), summaries.size(), summaries.totalElements(),
                summaries.totalPages(), summaries.hasNext());
    }

    @Override
    public List<AccuseDetailResponse> getOpenAccuses(String type, Long targetId) {
        return accuseService.getOpenAccuses(parseType(type).tableName(), targetId);
    }

    @Override
    @Transactional
    public void dismissAccuses(String type, Long targetId) {
        if (accuseService.closeOpenAccuses(parseType(type).tableName(), targetId) == 0) {
            throw new BusinessException(MemeErrorCode.MEME_ACCUSE_NOT_FOUND);
        }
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

    private static MemeAccuseType parseType(String type) {
        return MemeAccuseType.fromSlug(type)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INVALID_ACCUSE_TYPE));
    }

    /** 목록에 붙일 대상 정보. 대상이 속한 문서를 찾지 못하면 meme이 null이다 */
    private record TargetInfo(Long authorId, Meme meme, String text, String status) {
    }

    /** 대상 → (의견) → 문서 순으로 묶음 조회한다. 한 페이지당 쿼리는 종류별로 최대 3번이다 */
    private Map<Long, TargetInfo> loadTargetInfos(MemeAccuseType type, Collection<Long> targetIds) {
        return switch (type) {
            case MEME -> memeRepository.findByIdIn(targetIds).stream().collect(Collectors.toMap(Meme::getId,
                    meme -> new TargetInfo(meme.getUserId(), meme, meme.getTitle(), lower(meme.getStatus().name()))));
            case INTERPRETATION -> {
                List<MemeInterpretation> interpretations = interpretationRepository.findByIdIn(targetIds);
                Map<Long, Meme> memes = memesById(interpretations.stream().map(MemeInterpretation::getMemeId).toList());
                yield interpretations.stream().collect(Collectors.toMap(MemeInterpretation::getId,
                        interpretation -> new TargetInfo(interpretation.getUserId(),
                                memes.get(interpretation.getMemeId()), interpretationText(interpretation),
                                interpretation.isHidden() ? "hidden" : "public")));
            }
            case COMMENT -> {
                List<MemeComment> comments = commentRepository.findByIdIn(targetIds);
                Map<Long, MemeInterpretation> interpretations = interpretationRepository
                        .findByIdIn(comments.stream().map(MemeComment::getInterpretationId).distinct().toList())
                        .stream().collect(Collectors.toMap(MemeInterpretation::getId, Function.identity()));
                Map<Long, Meme> memes = memesById(
                        interpretations.values().stream().map(MemeInterpretation::getMemeId).toList());
                yield comments.stream().collect(Collectors.toMap(MemeComment::getId, comment -> {
                    MemeInterpretation interpretation = interpretations.get(comment.getInterpretationId());
                    Meme meme = interpretation == null ? null : memes.get(interpretation.getMemeId());
                    return new TargetInfo(comment.getUserId(), meme, comment.getContent(),
                            comment.isDeleted() ? "deleted" : "public");
                }));
            }
        };
    }

    private Map<Long, Meme> memesById(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return Map.of();
        }
        return memeRepository.findByIdIn(memeIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Meme::getId, Function.identity()));
    }

    /** 뜻과 설명을 빈 줄로 잇는다. 설명이 없으면 뜻만 */
    private static String interpretationText(MemeInterpretation interpretation) {
        String content = interpretation.getContent();
        return content == null || content.isBlank()
                ? interpretation.getMeaning()
                : interpretation.getMeaning() + "\n\n" + content;
    }

    private static MemeAccuseSummary toSummary(MemeAccuseType type, AccuseTargetSummary summary, TargetInfo info) {
        Meme meme = info == null ? null : info.meme();
        return new MemeAccuseSummary(
                type.slug(),
                summary.targetId(),
                summary.openCount(),
                summary.reasonCounts(),
                summary.lastAccusedAt(),
                info == null ? null : info.authorId(),
                meme == null ? null : meme.getId(),
                meme == null ? null : meme.getWord(),
                meme == null ? null : meme.getSourceUrl(),
                info == null ? null : info.text(),
                info == null ? null : info.status());
    }

    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
