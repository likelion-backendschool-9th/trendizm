package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse.TopOpinion;
import com.trendizm.backend.lookup.application.dto.MemeCardResponse;
import com.trendizm.backend.lookup.application.dto.command.MemeListQuery;
import com.trendizm.backend.lookup.application.event.MemeSearchedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.CountByKey;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeServiceImpl implements MemeService {

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    private final MemeCommentRepository commentRepository;
    private final MemberService memberService;
    private final AccuseService accuseService;
    private final ApplicationEventPublisher eventPublisher;

    /** 문서를 한 페이지 가져온 뒤, 그 문서들의 의견 수·대표 의견·댓글 수·닉네임을 문서마다 묻지 않고 한 번씩만 묻는다 */
    @Override
    public PageResponse<LookupMemesResponse> getMemes(MemeListQuery query) {
        Page<Meme> memes = findMemes(query);
        if (memes.isEmpty()) {
            return PageResponse.from(memes, LookupMemesResponse::from);
        }
        List<Long> memeIds = memes.map(Meme::getId).getContent();
        Map<Long, Long> opinionCounts = toMap(interpretationRepository.countPublicGroupByMemeId(memeIds));
        Map<Long, TopOpinion> topOpinions = topOpinions(memeIds);
        return PageResponse.from(memes, meme -> LookupMemesResponse.from(meme)
                .withOpinions(opinionCounts.getOrDefault(meme.getId(), 0L), topOpinions.get(meme.getId())));
    }

    private Page<Meme> findMemes(MemeListQuery query) {
        String keyword = query.keyword() == null ? "" : Meme.normalizeWord(query.keyword());
        String onlyUrl = urlPattern(query.site().getDomains());
        String exceptUrl = query.site() == MemeSite.OTHER ? urlPattern(MemeSite.knownDomains()) : "";
        Pageable pageable = PageRequest.of(query.page(), query.size());
        return switch (query.sort()) {
            case LATEST -> memeRepository.findWithOpinionsOrderByLatest(
                    Meme.VISIBLE_STATUSES, keyword, onlyUrl, exceptUrl, pageable);
            case OPINIONS -> memeRepository.findWithOpinionsOrderByOpinionCount(
                    Meme.VISIBLE_STATUSES, keyword, onlyUrl, exceptUrl, pageable);
        };
    }

    /**
     * 호스트가 이 도메인이거나 그 하위 도메인인 주소의 정규식. 도메인이 없으면 빈 문자열.
     * 예: tiktok.com → https://lite.tiktok.com/t/1은 맞고, https://nottiktok.com과 https://a.com/x.tiktok.com은 맞지 않는다.
     * 주소로 해석되지 않아 원문 그대로 저장된 값(SourceUrl)은 http://일 수 있다
     */
    private static String urlPattern(List<String> domains) {
        return domains.isEmpty() ? "" : domains.stream()
                .map(domain -> domain.replace(".", "[.]"))
                .collect(Collectors.joining("|", "^https?://([^/?:]*[.])?(", ")([/?:]|$)"));
    }

    /** 문서 id → 동의가 가장 많은 공개 의견 */
    private Map<Long, TopOpinion> topOpinions(List<Long> memeIds) {
        List<MemeInterpretation> opinions = interpretationRepository.findMostAgreedByMemeIds(memeIds);
        if (opinions.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> commentCounts = toMap(commentRepository.countVisibleGroupByInterpretationId(
                opinions.stream().map(MemeInterpretation::getId).toList()));
        Map<Long, MemberResponse> authors = memberService.getMembers(
                opinions.stream().map(MemeInterpretation::getUserId).collect(Collectors.toSet()));
        return opinions.stream().collect(Collectors.toMap(MemeInterpretation::getMemeId, opinion -> new TopOpinion(
                opinion.getId(),
                opinion.getMeaning(),
                opinion.getContent(),
                opinion.exampleLines(),
                MemeInterpretationServiceImpl.displayName(authors.get(opinion.getUserId())),
                opinion.getAgreeCount(),
                commentCounts.getOrDefault(opinion.getId(), 0L),
                opinion.getCreatedAt())));
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }

    @Override
    public PageResponse<LookupMemesResponse.Search> getMemesByWord(String word, String sourceUrl, Long viewerId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        if (sourceUrl == null || sourceUrl.isBlank()) {
            Page<Meme> memes = memeRepository.findByWordOrderByOpinionCount(
                    Meme.normalizeWord(word), Meme.VISIBLE_STATUSES, pageable);
            return PageResponse.from(memes,
                    responses(memes.getContent(), viewerId).andThen(LookupMemesResponse.Search::of));
        }
        // 의견 작성 때와 같은 규칙(커뮤니티 글은 사이트·게시판·글 id, 아니면 정규화한 주소)으로 찾아서,
        // 모바일·웹 링크 어느 쪽으로 찾아도 같은 문서가 나온다. 외부에는 접속하지 않는다(로그인 없이 부르는 GET이다)
        String normalizedWord = Meme.normalizeWord(word);
        List<Meme> found = SourcePost.parse(sourceUrl)
                .map(post -> memeRepository.findSamePost(normalizedWord, post))
                .orElseGet(() -> memeRepository.findByWordAndSourceUrl(normalizedWord, SourceUrl.normalize(sourceUrl)))
                .filter(meme -> !meme.isHidden())
                .stream().toList();
        // 결과는 0개 또는 1개라서 첫 페이지에만 담고, 목록(?q=만 보낼 때)과 같은 PageResponse 모양으로 준다
        Page<Meme> memes = new PageImpl<>(page == 0 ? found : List.of(), pageable, found.size());
        return PageResponse.from(memes,
                responses(memes.getContent(), viewerId).andThen(LookupMemesResponse.Search::of));
    }

    @Override
    public LookupMemeResponse getMeme(Long memeId, Long viewerId) {
        Meme meme = memeRepository.findById(memeId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_NOT_FOUND));
        return responses(List.of(meme), viewerId).apply(meme);
    }

    /** 문서들을 응답으로 바꾸는 함수. 내가 신고했는지를 한 번에 조회해 둔다. 내가 만든 문서는 신고할 수 없으므로 조회하지 않는다 */
    private Function<Meme, LookupMemeResponse> responses(List<Meme> memes, Long viewerId) {
        Set<Long> accused = accuseService.getAccusedTargetIds(Meme.TABLE_NAME, memes.stream()
                .filter(meme -> !meme.getUserId().equals(viewerId))
                .map(Meme::getId)
                .toList(), viewerId);
        return meme -> LookupMemeResponse.from(meme)
                .withViewer(meme.getUserId().equals(viewerId), accused.contains(meme.getId()));
    }

    /** 이벤트만 낸다. DB를 쓰지 않으므로 트랜잭션(DB 연결)을 잡지 않는다. 리스너는 트랜잭션이 없어도 받는다(fallbackExecution) */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recordSearch(String word, Long viewerId, String clientIp) {
        String normalized = Meme.normalizeWord(word);
        if (!normalized.isEmpty()) {
            eventPublisher.publishEvent(new MemeSearchedEvent(normalized, viewerId, clientIp));
        }
    }

    @Override
    public Set<String> findWordsWithPublicMemes(Collection<String> words) {
        if (words.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(memeRepository.findWordsWithMemes(words, List.of(MemeStatus.PUBLIC)));
    }

    /** 한 번에 읽고 ids 순서로 돌려준다. 숨겼거나 지운 문서는 뺀다 */
    @Override
    public List<MemeCardResponse> getVisibleMemes(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Meme> memes = memeRepository.findByIdIn(ids).stream()
                .filter(meme -> !meme.isHidden() && !meme.isDeleted())
                .collect(Collectors.toMap(Meme::getId, Function.identity()));
        return ids.stream().map(memes::get).filter(Objects::nonNull).map(MemeCardResponse::from).toList();
    }
}
