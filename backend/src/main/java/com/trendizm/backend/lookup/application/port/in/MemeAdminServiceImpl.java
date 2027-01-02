package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeActivityCountsResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStatsResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummaryResponse;
import com.trendizm.backend.lookup.application.dto.MemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.event.MemeTitleChangedEvent;
import com.trendizm.backend.lookup.application.dto.MemeMemberActivityResponse;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.lookup.application.port.MemeThumbnailService;
import com.trendizm.backend.lookup.application.port.out.external.CountByKey;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.MemeStatusCount;
import com.trendizm.backend.lookup.application.port.out.external.ThumbnailStorage;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeAdminServiceImpl implements MemeAdminService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private static final String HTTPS = "https://";
    private static final List<MemeStatus> HIDDEN = List.of(MemeStatus.HIDDEN);
    /** 관리자 패널에 한 번에 주는 의견 수. 신뢰도순 앞쪽만 본다 */
    private static final int INTERPRETATION_LIMIT = 50;

    private final MemeRepository memeRepository;
    private final MemberService memberService;
    private final MemeInterpretationRepository interpretationRepository;
    private final MemeCommentRepository commentRepository;
    private final MemeThumbnailService thumbnailService;
    private final ThumbnailStorage thumbnailStorage;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    /** 문서를 한 페이지 가져온 뒤 그 문서들의 의견 수를 한 번에 센다(쿼리 3번: 목록, 전체 수, 의견 수) */
    @Override
    public PageResponse<MemeAdminSummaryResponse> getMemes(String status, String keyword, int page, int size) {
        return toSummaries(findMemes(parseStatuses(status), keyword, PageRequest.of(page, size, LATEST_FIRST)));
    }

    private PageResponse<MemeAdminSummaryResponse> toSummaries(Page<Meme> memes) {
        Map<Long, Long> counts = memes.isEmpty() ? Map.of()
                : toMap(interpretationRepository.countPublicGroupByMemeId(memes.map(Meme::getId).getContent()));
        return PageResponse.from(memes, meme -> new MemeAdminSummaryResponse(meme.getId(), meme.getWord(), meme.getTitle(),
                meme.getSourceUrl(), meme.getThumbnail(), meme.getStatus().name().toLowerCase(Locale.ROOT),
                counts.getOrDefault(meme.getId(), 0L), meme.getCreatedAt()));
    }

    @Override
    public PageResponse<MemeAdminSummaryResponse> getMemesIn(Collection<Long> ids, String keyword, int page, int size) {
        String word = keyword == null ? "" : Meme.normalizeWord(keyword);
        String urlKeyword = word.isEmpty() ? "" : sourceUrlKeyword(word).toLowerCase(Locale.ROOT);
        Optional<SourcePost> post = word.isEmpty() ? Optional.empty() : sourcePostKeyword(keyword);
        List<Meme> matched = ids.isEmpty() ? List.of() : memeRepository.findByIdIn(ids).stream()
                .filter(meme -> !meme.isDeleted())
                .filter(meme -> word.isEmpty() || meme.getWord().contains(word)
                        || post.map(found -> samePost(meme, found)).orElse(false)
                        || meme.getSourceUrl().toLowerCase(Locale.ROOT).contains(urlKeyword))
                .sorted(Comparator.comparing(Meme::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Meme::getId, Comparator.reverseOrder()))
                .toList();
        int from = (int) Math.min((long) page * size, matched.size());
        List<Meme> content = matched.subList(from, Math.min(from + size, matched.size()));
        return toSummaries(new PageImpl<>(content, PageRequest.of(page, size, LATEST_FIRST), matched.size()));
    }

    @Override
    public MemeAdminStatsResponse getStats() {
        Map<Boolean, Long> counts = memeRepository.countGroupByStatus().stream()
                .collect(Collectors.partitioningBy(row -> Meme.VISIBLE_STATUSES.contains(row.status()),
                        Collectors.summingLong(MemeStatusCount::count)));
        long visible = counts.get(true);
        long hidden = counts.get(false);
        return new MemeAdminStatsResponse(visible + hidden, visible, hidden);
    }

    @Override
    public Map<Long, MemeActivityCountsResponse> getActivityCounts(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> interpretations = toMap(interpretationRepository.countGroupByUserId(memberIds));
        Map<Long, Long> comments = toMap(commentRepository.countGroupByUserId(memberIds));
        return memberIds.stream().distinct().collect(Collectors.toMap(Function.identity(), id ->
                new MemeActivityCountsResponse(interpretations.getOrDefault(id, 0L), comments.getOrDefault(id, 0L))));
    }

    /**
     * 숨긴 문서도 의견을 준다. AI 검토 대상은 임베딩에 넣는 공개 상위 의견과 같은 조회다.
     * 숨긴 의견은 그 조회에 없으므로 aiReviewed가 false다.
     */
    @Override
    public List<AdminMemeInterpretationsResponse> getInterpretations(Long memeId) {
        requireExisting(memeId);
        List<MemeInterpretation> opinions = interpretationRepository.findByMemeIdAndDeletedAtIsNullOrderByTrust(
                memeId, PageRequest.of(0, INTERPRETATION_LIMIT));
        Set<Long> reviewed = interpretationRepository
                .findTopByMemeIdOrderByTrust(memeId, PageRequest.of(0, MemeEmbeddingServiceImpl.TOP_OPINIONS)).stream()
                .map(MemeInterpretation::getId)
                .collect(Collectors.toSet());
        Map<Long, String> nicknames = nicknames(opinions.stream().map(MemeInterpretation::getUserId).toList());
        return opinions.stream()
                .map(opinion -> AdminMemeInterpretationsResponse.from(opinion)
                        .withAuthor(nicknames.get(opinion.getUserId()))
                        .withAiReviewed(reviewed.contains(opinion.getId())))
                .toList();
    }

    /** 회원 id → 닉네임. 탈퇴했거나 없는 회원은 "탈퇴한 회원" */
    private Map<Long, String> nicknames(Collection<Long> userIds) {
        Set<Long> ids = new HashSet<>(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, MemberResponse> members = memberService.getMembers(ids);
        return ids.stream().collect(Collectors.toMap(Function.identity(),
                id -> MemeInterpretationServiceImpl.displayName(members.get(id))));
    }

    /** 의견 목록과 그 페이지의 밈 문서를 한 번에 읽는다 */
    @Override
    public PageResponse<MemeMemberActivityResponse> getMemberOpinions(Long memberId, int page, int size) {
        Page<MemeInterpretation> opinions = interpretationRepository.findByUserIdAndDeletedAtIsNull(memberId, latest(page, size));
        Map<Long, Meme> memes = memesById(opinions.getContent().stream().map(MemeInterpretation::getMemeId).distinct().toList());
        return PageResponse.from(opinions, opinion -> {
            Meme meme = memes.get(opinion.getMemeId());
            boolean hidden = opinion.isHidden();
            return new MemeMemberActivityResponse(opinion.getId(), opinion.getCreatedAt(), opinion.getMeaning(), opinion.getContent(),
                    hidden, opinion.getMemeId(), meme == null ? "" : meme.getWord(), !hidden && visible(meme));
        });
    }

    /** 댓글 목록, 그 의견, 밈 문서를 페이지 단위로 한 번씩 읽는다 */
    @Override
    public PageResponse<MemeMemberActivityResponse> getMemberComments(Long memberId, int page, int size) {
        Page<MemeComment> comments = commentRepository.findByUserIdAndDeletedAtIsNull(memberId, latest(page, size));
        List<Long> interpretationIds = comments.getContent().stream().map(MemeComment::getInterpretationId).distinct().toList();
        Map<Long, MemeInterpretation> interpretations = interpretationIds.isEmpty() ? Map.of()
                : interpretationRepository.findByIdIn(interpretationIds).stream()
                .collect(Collectors.toMap(MemeInterpretation::getId, Function.identity()));
        Map<Long, Meme> memes = memesById(interpretations.values().stream().map(MemeInterpretation::getMemeId).distinct().toList());
        return PageResponse.from(comments, comment -> {
            MemeInterpretation interpretation = interpretations.get(comment.getInterpretationId());
            Meme meme = interpretation == null ? null : memes.get(interpretation.getMemeId());
            long targetId = interpretation == null ? 0L : interpretation.getMemeId();
            boolean openable = interpretation != null && !interpretation.isHidden() && !interpretation.isDeleted() && visible(meme);
            return new MemeMemberActivityResponse(comment.getId(), comment.getCreatedAt(), null, comment.getContent(),
                    false, targetId, meme == null ? "" : meme.getWord(), openable);
        });
    }

    private Map<Long, Meme> memesById(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return Map.of();
        }
        return memeRepository.findByIdIn(memeIds).stream().collect(Collectors.toMap(Meme::getId, Function.identity()));
    }

    /** 사용자 목록에 보이는 문서. 숨기거나 지운 문서는 빠진다 */
    private static boolean visible(Meme meme) {
        return meme != null && !meme.isHidden() && !meme.isDeleted();
    }

    private static Pageable latest(int page, int size) {
        return PageRequest.of(page, size, LATEST_FIRST);
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }

    private Page<Meme> findMemes(Collection<MemeStatus> statuses, String keyword, Pageable pageable) {
        String word = keyword == null ? "" : Meme.normalizeWord(keyword);
        // 빈 검색어는 모든 문서에 들어 있는 것으로 나오므로 아예 거르지 않는다
        if (word.isEmpty()) {
            return memeRepository.findByStatusInAndDeletedAtIsNull(statuses, pageable);
        }
        // 커뮤니티 글 주소를 넣으면 그 글의 문서를 찾는다. 커뮤니티 글은 주소를 저장하지 않아서 주소 글자로는 찾을 수 없다
        Optional<SourcePost> post = sourcePostKeyword(keyword);
        if (post.isPresent()) {
            return memeRepository.findAdminBySourcePost(statuses, post.get().site(), post.get().subforum(),
                    post.get().postId(), !post.get().site().isPostIdPerSubforum(), pageable);
        }
        return memeRepository.findByStatusInAndDeletedAtIsNullAndWordContainingOrStatusInAndDeletedAtIsNullAndSourceUrlContainingIgnoreCase(
                statuses, word, statuses, sourceUrlKeyword(word), pageable);
    }

    /**
     * 검색어가 커뮤니티 글 주소면 그 글. https:// 없이 붙여 넣은 주소도 받는다.
     * 소문자로 바꾼 검색어(Meme.normalizeWord)가 아니라 원래 검색어로 나눈다. 주소 조각은 대소문자를 구분한다(보배드림 No=, 블라인드 글 id)
     */
    private static Optional<SourcePost> sourcePostKeyword(String keyword) {
        String url = Meme.stripInvisible(keyword);
        return SourcePost.parse(url.contains("://") ? url : HTTPS + url);
    }

    /** 문서의 출처가 그 글인지. 게시판은 저장소 조회(findByWordAndSourcePost)와 같이 본다 */
    private static boolean samePost(Meme meme, SourcePost post) {
        return meme.getSourcePost()
                .filter(found -> found.site() == post.site() && found.postId().equals(post.postId())
                        && (!post.site().isPostIdPerSubforum() || found.subforum().equals(post.subforum())))
                .isPresent();
    }

    /**
     * 출처 주소에서 찾을 글자. 복사할 때 딸려 온 보이지 않는 문자를 지우려고 Meme.normalizeWord를 거친 검색어를 받는다
     * (소문자가 되지만 주소는 대소문자를 구분하지 않고 찾는다). 저장할 때와 같이 정규화해서 공유 링크나 www가 붙은 주소로도 찾는다.
     * https:// 없이 붙여 넣은 주소(youtu.be/abc)는 붙여서 정규화한 뒤 다시 뗀다.
     * 쓰다 만 주소("www.")처럼 정규화하고 남는 글자가 없으면 모든 문서가 나오므로 받은 글자 그대로 찾는다
     */
    private static String sourceUrlKeyword(String word) {
        boolean hasScheme = word.contains("://");
        String normalized = SourceUrl.normalize(hasScheme ? word : HTTPS + word);
        String withoutScheme = normalized.startsWith(HTTPS) ? normalized.substring(HTTPS.length()) : normalized;
        if (withoutScheme.isEmpty()) {
            return word;
        }
        return hasScheme ? normalized : withoutScheme;
    }

    private static Collection<MemeStatus> parseStatuses(String status) {
        return switch (status == null ? "" : status.strip().toLowerCase(Locale.ROOT)) {
            case "all" -> List.of(MemeStatus.values());
            case "visible" -> Meme.VISIBLE_STATUSES;
            case "hidden" -> HIDDEN;
            default -> throw new BusinessException(MemeErrorCode.MEME_INVALID_STATUS_FILTER);
        };
    }

    @Override
    @Transactional
    public MemeAdminSummaryResponse changeTitle(Long memeId, String title) {
        Meme meme = requireEditable(memeId);
        meme.changeTitle(title);
        // 제목은 AI 검색 임베딩 텍스트에 들어간다. 커밋된 뒤 다시 만든다(같은 텍스트면 Gemini를 부르지 않는다)
        eventPublisher.publishEvent(new MemeTitleChangedEvent(meme.getId()));
        return summaryOf(meme);
    }

    @Override
    @Transactional
    public MemeAdminSummaryResponse removeThumbnail(Long memeId) {
        Meme meme = requireEditable(memeId);
        String filename = meme.getThumbnail();
        if (filename != null) {
            meme.clearThumbnail();
            discardAfterCommit(filename);
        }
        return summaryOf(meme);
    }

    /**
     * 이미지 받기는 트랜잭션 밖에서 한다. 외부 접속 동안 DB 연결을 잡지 않기 위해서다.
     * 받은 파일을 문서에 기록하는 일만 짧은 트랜잭션으로 한다.
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MemeThumbnailRefreshResponse refreshThumbnail(Long memeId) {
        String sourceUrl = requireExisting(memeId).getSourceUrl();
        Optional<String> saved = thumbnailService.saveFromSource(sourceUrl);
        if (saved.isEmpty()) {
            return new MemeThumbnailRefreshResponse(false, summaryOf(requireExisting(memeId)));
        }
        String filename = saved.get();
        try {
            MemeAdminSummaryResponse summary = transactionTemplate.execute(status -> {
                Meme locked = requireEditable(memeId);
                String previous = locked.getThumbnail();
                locked.changeThumbnail(filename);
                if (previous != null && !previous.equals(filename)) {
                    discardAfterCommit(previous);
                }
                return summaryOf(locked);
            });
            return new MemeThumbnailRefreshResponse(true, summary);
        } catch (RuntimeException e) {
            try {
                thumbnailStorage.delete(filename);
            } catch (RuntimeException deleteError) {
                e.addSuppressed(deleteError);
            }
            throw e;
        }
    }

    private Meme requireExisting(Long memeId) {
        return memeRepository.findById(memeId)
                .filter(meme -> !meme.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
    }

    private Meme requireEditable(Long memeId) {
        return memeRepository.findByIdForUpdate(memeId)
                .filter(meme -> !meme.isDeleted())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
    }

    private MemeAdminSummaryResponse summaryOf(Meme meme) {
        long interpretations = toMap(interpretationRepository.countPublicGroupByMemeId(List.of(meme.getId())))
                .getOrDefault(meme.getId(), 0L);
        return new MemeAdminSummaryResponse(meme.getId(), meme.getWord(), meme.getTitle(), meme.getSourceUrl(),
                meme.getThumbnail(), meme.getStatus().name().toLowerCase(Locale.ROOT), interpretations, meme.getCreatedAt());
    }

    /** 문서 삭제(MemeDeletedEvent)와 같이, 커밋된 뒤에만 파일을 지운다. 롤백되면 파일도 남긴다 */
    private void discardAfterCommit(String filename) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    thumbnailStorage.delete(filename);
                } catch (RuntimeException e) {
                    log.warn("썸네일 삭제 실패 filename={}", filename, e);
                }
            }
        });
    }
}
