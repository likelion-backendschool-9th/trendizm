package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.AddMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeCreatedEvent;
import com.trendizm.backend.lookup.application.event.MemeDeletedEvent;
import com.trendizm.backend.lookup.application.event.MemeInterpretationAddedEvent;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationResponse;
import com.trendizm.backend.lookup.application.event.MemeInterpretationVotedEvent;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationVoteResponse;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.VoteMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.event.MemeViewedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.in.lib.MemeInterpretationExamples;
import com.trendizm.backend.lookup.application.port.MemeInterpretationSort;
import com.trendizm.backend.lookup.application.port.out.external.CountByKey;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationVoteRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.MyVote;
import com.trendizm.backend.lookup.application.port.out.external.VoteCounts;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.MemeVoteType;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeInterpretationServiceImpl implements MemeInterpretationService {

    /** 탈퇴했거나 없는 회원의 표시 이름 (item·rating과 같은 문구) */
    static final String UNKNOWN_AUTHOR = "탈퇴한 회원";

    /** 최신순. 같은 시각이면 나중에 저장한 의견이 먼저 */
    private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    private final MemeInterpretationVoteRepository voteRepository;
    private final MemeCommentRepository commentRepository;
    private final MemberService memberService;
    private final AccuseService accuseService;
    /** 커밋 뒤 처리할 이벤트를 발행한다: 알림(notification)·썸네일 저장(MemeThumbnailServiceImpl). lookup은 알림 도메인을 직접 부르지 않는다 */
    private final ApplicationEventPublisher eventPublisher;

    /** 문서 생성과 의견 저장이 한 트랜잭션이라, 의견 저장이 실패하면 새 문서도 롤백되어 빈 문서가 남지 않는다 */
    @Override
    @Transactional
    public LookupInterpretationsResponse createInterpretation(CreateMemeInterpretationCommand command) {
        List<String> examples = MemeInterpretationExamples.normalize(command.examples());
        String word = Meme.normalizeWord(command.word());
        // 요청 검증(100자)은 바꾸기 전 길이라, 소문자로 바꾸며 길어진 단어는 여기서 막는다.
        // 막지 않으면 DB 길이 오류(500)가 난다
        // @NotBlank는 폭 없는 공백 같은 보이지 않는 문자를 공백으로 보지 않아서, 지운 뒤에 다시 확인한다
        if (word.isEmpty()) {
            throw new BusinessException(MemeErrorCode.MEME_WORD_BLANK);
        }
        if (word.length() > Meme.MAX_WORD_LENGTH) {
            throw new BusinessException(MemeErrorCode.MEME_WORD_TOO_LONG);
        }
        Optional<SourcePost> post = SourcePost.parse(command.sourceUrl());
        String sourceUrl = post.isPresent() ? null : SourceUrl.normalize(command.sourceUrl());
        if (sourceUrl != null && sourceUrl.length() > Meme.MAX_SOURCE_URL_LENGTH) {
            throw new BusinessException(MemeErrorCode.MEME_SOURCE_URL_TOO_LONG);
        }
        // 같은 단어·출처를 동시에 만드는 요청은 MemeCreateServiceImpl의 잠금에서 줄을 서고, 커밋 뒤에 다음 요청이 들어온다
        // 숨김 문서도 찾아야 한다. 공개 문서만 찾으면 숨김 문서와 같은 출처의 문서를 하나 더 만든다
        Optional<Meme> same = post.isPresent()
                ? memeRepository.findSamePostForUpdate(word, post.get())
                : memeRepository.findByWordAndSourceUrlForUpdate(word, sourceUrl);
        Meme meme = same
                .map(found -> found.isDeleted() ? reviveMeme(found, command) : found)
                .orElseGet(() -> createMeme(command));
        if (meme.isHidden()) {
            throw new BusinessException(MemeErrorCode.MEME_NOT_FOUND);
        }
        return LookupInterpretationsResponse.of(
                saveInterpretation(meme, command.userId(), command.meaning(), command.content(), examples));
    }

    @Override
    @Transactional
    public LookupMemeInterpretationsResponse addInterpretation(AddMemeInterpretationCommand command) {
        List<String> examples = MemeInterpretationExamples.normalize(command.examples());
        Meme meme = memeRepository.findByIdForUpdate(command.memeId())
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        return LookupMemeInterpretationsResponse.of(
                saveInterpretation(meme, command.userId(), command.meaning(), command.content(), examples));
    }

    /**
     * 문서 주인에게 새 해석 알림이 가도록 이벤트를 발행한다. 주인이 직접 쓴 해석이면 알림 쪽에서 거른다.
     * 의견이 바뀌었다는 이벤트(MemeOpinionsChangedEvent)도 발행한다.
     */
    private LookupInterpretationResponse saveInterpretation(
            Meme meme, Long userId, String meaning, String content, List<String> examples) {
        MemeInterpretation interpretation = interpretationRepository.save(
                MemeInterpretation.create(meme.getId(), userId, meaning, content, examples));
        eventPublisher.publishEvent(new MemeInterpretationAddedEvent(
                meme.getId(), interpretation.getId(), meme.getUserId(), userId, meme.getWord()));
        eventPublisher.publishEvent(new MemeOpinionsChangedEvent(meme.getId()));
        return LookupInterpretationResponse.from(interpretation)
                .withAuthor(nicknames(Set.of(userId)).get(userId))
                .withViewer(true, false);
    }

    /**
     * 같은 단어에 경고 문서가 있으면 새 문서도 경고 상태로 만든다(경고는 단어 단위).
     * 관리자가 경고를 거는 순간과 겹치면 새 문서가 공개로 남을 수 있는데, 드물고 경고를 다시 걸면 해결되어 허용한다
     */
    private Meme createMeme(CreateMemeInterpretationCommand command) {
        Meme meme = Meme.create(command.word(), command.userId(), command.sourceUrl(), command.title());
        if (isWarnedWord(meme)) {
            meme.warn();
        }
        Meme saved = memeRepository.saveAndFlush(meme);
        // 썸네일은 이 트랜잭션이 커밋된 뒤 따로 받아 저장한다(MemeThumbnailServiceImpl). 롤백되면 실행되지 않는다
        eventPublisher.publishEvent(new MemeCreatedEvent(saved.getId()));
        return saved;
    }

    private boolean isWarnedWord(Meme meme) {
        return memeRepository.existsByWordAndStatus(meme.getWord(), MemeStatus.WARNED);
    }

    /** 만든 사람이 지운 문서를 새로 쓴 사람의 문서로 되살린다. 옛 의견은 지운 채로 둔다. 새 문서처럼 썸네일도 다시 받는다 */
    private Meme reviveMeme(Meme deleted, CreateMemeInterpretationCommand command) {
        MemeStatus status = isWarnedWord(deleted) ? MemeStatus.WARNED : MemeStatus.PUBLIC;
        memeRepository.revive(deleted.getId(), command.userId(), command.title(), status, LocalDateTime.now());
        eventPublisher.publishEvent(new MemeCreatedEvent(deleted.getId()));
        return memeRepository.findById(deleted.getId()).orElseThrow();
    }

    @Override
    @Transactional
    public LookupInterpretationResponse updateInterpretation(UpdateMemeInterpretationCommand command) {
        List<String> examples = MemeInterpretationExamples.normalize(command.examples());
        MemeInterpretation interpretation = getOwnInterpretation(command.interpretationId(), command.userId());
        interpretation.edit(command.meaning(), command.content(), examples);
        // updated_at은 flush할 때 채워지므로, 응답에 새 수정 시각이 나가도록 먼저 반영한다 (댓글 수정과 같은 방식)
        interpretationRepository.flush();
        eventPublisher.publishEvent(new MemeOpinionsChangedEvent(interpretation.getMemeId()));
        return responses(List.of(interpretation), command.userId()).apply(interpretation);
    }

    /**
     * 문서를 잠가서, 지우는 사이 다른 사람이 쓴 의견이 지운 문서에 달리지 않게 한다.
     * 문서는 잠그면서 처음 읽는다. 먼저 읽어 두면 잠근 뒤에도 그때의 썸네일·숨김 상태를 그대로 쓴다
     */
    @Override
    @Transactional
    public void deleteInterpretation(Long interpretationId, Long userId) {
        MemeInterpretation interpretation = interpretationRepository.findById(interpretationId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        requireAuthor(interpretation, userId);
        Meme meme = memeRepository.findByIdForUpdate(interpretation.getMemeId())
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        List<MemeInterpretation> remaining = interpretationRepository.findByMemeIdAndDeletedAtIsNull(meme.getId());
        if (!remaining.contains(interpretation)) {
            // 잠금을 기다리는 사이 다른 요청이 먼저 지웠다
            throw new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND);
        }
        boolean last = remaining.size() == 1;
        if (hasReaction(interpretation) || (last && isAccused(meme))) {
            throw new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_DELETABLE);
        }
        LocalDateTime now = LocalDateTime.now();
        interpretation.markDeleted(now);
        if (last) {
            markDeleted(meme, now);
        } else {
            eventPublisher.publishEvent(new MemeOpinionsChangedEvent(meme.getId()));
        }
    }

    @Override
    @Transactional
    public void deleteMeme(Long memeId, Long userId) {
        Meme meme = memeRepository.findByIdForUpdate(memeId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        if (!meme.getUserId().equals(userId)) {
            throw new BusinessException(MemeErrorCode.MEME_FORBIDDEN);
        }
        List<MemeInterpretation> remaining = interpretationRepository.findByMemeIdAndDeletedAtIsNull(memeId);
        // 관리자가 숨긴 내 의견은 처리 기록이 걸려 있어서 함께 지우지 않는다
        boolean onlyMine = remaining.stream().allMatch(interpretation ->
                interpretation.isWrittenBy(userId) && !interpretation.isHidden() && !hasReaction(interpretation));
        if (!onlyMine || isAccused(meme)) {
            throw new BusinessException(MemeErrorCode.MEME_NOT_DELETABLE);
        }
        LocalDateTime now = LocalDateTime.now();
        remaining.forEach(interpretation -> interpretation.markDeleted(now));
        markDeleted(meme, now);
    }

    private void markDeleted(Meme meme, LocalDateTime now) {
        String thumbnail = meme.getThumbnail();
        meme.markDeleted(now);
        eventPublisher.publishEvent(new MemeDeletedEvent(meme.getId(), thumbnail));
        eventPublisher.publishEvent(new MemeVisibilityChangedEvent(meme.getId()));
    }

    /** 다른 사람의 투표나 댓글, 또는 의견·댓글에 들어온 신고가 있는지. 작성자 자신의 투표와 댓글은 세지 않는다 */
    private boolean hasReaction(MemeInterpretation interpretation) {
        Long id = interpretation.getId();
        Long author = interpretation.getUserId();
        return voteRepository.existsByInterpretationIdAndUserIdNot(id, author)
                || commentRepository.existsByInterpretationIdAndUserIdNotAndDeletedAtIsNull(id, author)
                || accuseService.hasAccuses(MemeInterpretation.TABLE_NAME, List.of(id))
                || accuseService.hasAccuses(MemeComment.TABLE_NAME, commentRepository.findActiveIdsByInterpretationId(id));
    }

    private boolean isAccused(Meme meme) {
        return accuseService.hasAccuses(Meme.TABLE_NAME, List.of(meme.getId()));
    }

    private MemeInterpretation getOwnInterpretation(Long interpretationId, Long userId) {
        MemeInterpretation interpretation = getVisibleInterpretation(interpretationId);
        requireAuthor(interpretation, userId);
        return interpretation;
    }

    private static void requireAuthor(MemeInterpretation interpretation, Long userId) {
        if (!interpretation.isWrittenBy(userId)) {
            throw new BusinessException(MemeErrorCode.MEME_INTERPRETATION_FORBIDDEN);
        }
    }

    @Override
    public PageResponse<LookupMemeInterpretationsResponse> getInterpretations(
            Long memeId, Long viewerId, MemeInterpretationSort sort, int page, int size) {
        Meme meme = memeRepository.findById(memeId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        Page<MemeInterpretation> interpretations = switch (sort) {
            case TRUST -> interpretationRepository.findByMemeIdOrderByTrust(meme.getId(), PageRequest.of(page, size));
            case LATEST -> interpretationRepository.findByMemeIdAndStatus(
                    meme.getId(), MemeInterpretationStatus.PUBLIC, PageRequest.of(page, size, LATEST_FIRST));
        };
        List<MemeInterpretation> content = interpretations.getContent();
        // 검색 결과 화면은 고른 문서의 의견 첫 페이지를 부른다. 그때를 "문서를 봤다"로 알린다(최근 본 밈, #194)
        if (page == 0 && viewerId != null) {
            eventPublisher.publishEvent(new MemeViewedEvent(meme.getId(), viewerId));
        }
        return PageResponse.from(interpretations,
                responses(content, viewerId).andThen(LookupMemeInterpretationsResponse::of));
    }

    @Override
    public LookupInterpretationResponse getInterpretation(Long interpretationId, Long viewerId) {
        MemeInterpretation interpretation = getVisibleInterpretation(interpretationId);
        return responses(List.of(interpretation), viewerId).apply(interpretation);
    }

    /** 의견들을 응답으로 바꾸는 함수. 작성자 닉네임·댓글 수·내 투표·내가 신고했는지를 의견마다 묻지 않고 한 번에 조회해 둔다 */
    private Function<MemeInterpretation, LookupInterpretationResponse> responses(
            List<MemeInterpretation> interpretations, Long viewerId) {
        if (interpretations.isEmpty()) {
            return LookupInterpretationResponse::from;
        }
        List<Long> ids = interpretations.stream().map(MemeInterpretation::getId).toList();
        Map<Long, String> nicknames = nicknames(interpretations.stream().map(MemeInterpretation::getUserId).toList());
        Map<Long, String> myVotes = myVotes(viewerId, ids);
        Map<Long, Long> commentCounts = commentRepository.countVisibleGroupByInterpretationId(ids).stream()
                .collect(Collectors.toMap(CountByKey::key, CountByKey::count));
        // 내 의견은 신고할 수 없으므로 조회하지 않는다
        Set<Long> accused = accuseService.getAccusedTargetIds(MemeInterpretation.TABLE_NAME, interpretations.stream()
                .filter(interpretation -> !interpretation.getUserId().equals(viewerId))
                .map(MemeInterpretation::getId)
                .toList(), viewerId);
        return interpretation -> LookupInterpretationResponse.from(interpretation)
                .withAuthor(nicknames.get(interpretation.getUserId()))
                .withMyVote(myVotes.get(interpretation.getId()))
                .withCommentCount(commentCounts.getOrDefault(interpretation.getId(), 0L))
                .withViewer(interpretation.getUserId().equals(viewerId), accused.contains(interpretation.getId()));
    }

    /**
     * 투표 수는 실제로 바뀐 행이 있을 때만 고친다(insertIfAbsent·changeType의 반환값).
     * 그래서 같은 사람이 동시에 여러 번 보내도 수가 한 번만 바뀐다.
     * 동의가 새로 들어왔을 때만(처음 동의, 비동의 → 동의) 해석 작성자에게 알림 이벤트를 발행한다.
     * 투표가 실제로 바뀌면(동의·비동의 모두) 신뢰도 순서가 달라질 수 있어서 MemeOpinionsChangedEvent도 발행한다.
     */
    @Override
    @Transactional
    public LookupInterpretationVoteResponse vote(VoteMemeInterpretationCommand command) {
        MemeInterpretation interpretation = interpretationRepository.findById(command.interpretationId())
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        // 공개 여부를 확인하며 읽은 문서를 알림 이벤트의 단어에도 쓴다(다시 조회하지 않는다)
        Meme meme = getVisibleMeme(interpretation);
        Long interpretationId = interpretation.getId();
        MemeVoteType type = command.type();
        boolean agree = type == MemeVoteType.AGREE;
        boolean changed = false;
        if (voteRepository.insertIfAbsent(interpretationId, command.userId(), type.name()) == 1) {
            interpretationRepository.addVoteCounts(interpretationId, agree ? 1 : 0, agree ? 0 : 1);
            changed = true;
        } else if (voteRepository.changeType(interpretationId, command.userId(), type) == 1) {
            interpretationRepository.addVoteCounts(interpretationId, agree ? 1 : -1, agree ? -1 : 1);
            changed = true;
        }
        LookupInterpretationVoteResponse result = currentState(interpretationId, command.userId());
        if (changed) {
            eventPublisher.publishEvent(new MemeOpinionsChangedEvent(meme.getId()));
        }
        if (changed && agree) {
            eventPublisher.publishEvent(new MemeInterpretationVotedEvent(meme.getId(), interpretationId,
                    interpretation.getUserId(), command.userId(), meme.getWord(), result.agreeCount()));
        }
        return result;
    }

    @Override
    @Transactional
    public LookupInterpretationVoteResponse cancelVote(Long interpretationId, Long userId) {
        MemeInterpretation interpretation = getVisibleInterpretation(interpretationId);
        Long id = interpretation.getId();
        voteRepository.findMyVote(id, userId).ifPresent(vote -> {
            boolean agree = vote.type() == MemeVoteType.AGREE;
            // 조회한 뒤 다른 요청이 먼저 지우거나 바꿨으면 0이 나오고 수를 고치지 않는다
            if (voteRepository.deleteByInterpretationIdAndUserIdAndType(id, userId, vote.type()) == 1) {
                interpretationRepository.addVoteCounts(id, agree ? -1 : 0, agree ? 0 : -1);
                eventPublisher.publishEvent(new MemeOpinionsChangedEvent(interpretation.getMemeId()));
            }
        });
        return currentState(id, userId);
    }

    /** 의견이 없거나, 의견이 숨김이거나, 그 의견의 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND */
    private MemeInterpretation getVisibleInterpretation(Long interpretationId) {
        MemeInterpretation interpretation = interpretationRepository.findById(interpretationId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        getVisibleMeme(interpretation);
        return interpretation;
    }

    /** 해석이 달린 문서. 문서가 없거나 숨겨졌으면 해석도 없는 것으로 본다(MEME_INTERPRETATION_NOT_FOUND) */
    private Meme getVisibleMeme(MemeInterpretation interpretation) {
        return memeRepository.findById(interpretation.getMemeId())
                .filter(meme -> !meme.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
    }

    /**
     * 처리 후의 수와 내 투표. 엔티티 대신 projection으로 읽어서, 바뀐 행이 없어 영속성 컨텍스트가 비워지지 않았거나
     * 그사이 다른 요청이 투표를 바꿨어도 트랜잭션 초반에 읽은 값이 아니라 DB 값을 돌려준다
     */
    private LookupInterpretationVoteResponse currentState(Long interpretationId, Long userId) {
        VoteCounts counts = interpretationRepository.findVoteCountsById(interpretationId)
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INTERPRETATION_NOT_FOUND));
        String myVote = voteRepository.findMyVote(interpretationId, userId).map(vote -> vote.type().slug()).orElse(null);
        return new LookupInterpretationVoteResponse(interpretationId, counts.agreeCount(), counts.disagreeCount(), myVote);
    }

    /** 회원 id → 닉네임. 목록의 작성자를 한 번에 가져온다. 탈퇴했거나 없는 회원은 UNKNOWN_AUTHOR */
    private Map<Long, String> nicknames(Collection<Long> userIds) {
        Set<Long> ids = new HashSet<>(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, MemberResponse> members = memberService.getMembers(ids);
        return ids.stream().collect(Collectors.toMap(Function.identity(), id -> displayName(members.get(id))));
    }

    /** 탈퇴했거나 없는 회원은 UNKNOWN_AUTHOR. 문서 목록(MemeServiceImpl)도 쓴다 */
    static String displayName(MemberResponse member) {
        return member == null || member.withdrawn() ? UNKNOWN_AUTHOR : member.nickname();
    }

    /** 의견 id → 내 투표 slug. 비로그인이거나 투표하지 않은 의견은 없다 */
    private Map<Long, String> myVotes(Long viewerId, Collection<Long> interpretationIds) {
        if (viewerId == null || interpretationIds.isEmpty()) {
            return Map.of();
        }
        return voteRepository.findMyVotes(viewerId, interpretationIds).stream()
                .collect(Collectors.toMap(MyVote::interpretationId, vote -> vote.type().slug()));
    }
}
