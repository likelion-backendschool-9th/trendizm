package com.trendizm.backend.item.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemResponse;
import com.trendizm.backend.item.application.dto.ItemsCommentResponse;
import com.trendizm.backend.item.application.dto.ItemsRecommendationUnlockResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.ItemAdjacentResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionLinkResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.event.ItemCommentAddedEvent;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.ItemPreviewResponse;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.dto.ItemsBlocksResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionConditionsResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionSummaryResponse;
import com.trendizm.backend.item.application.event.ItemRecommendationAddedEvent;
import com.trendizm.backend.item.application.dto.ItemsUnlockedMeResponse;
import com.trendizm.backend.item.application.event.ItemUnlockedEvent;
import com.trendizm.backend.item.application.dto.command.UpdateItemCommentCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemCommentSort;
import com.trendizm.backend.item.application.port.ItemQuestionSort;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.application.port.out.ItemCommentLikeRepository;
import com.trendizm.backend.item.application.port.out.ItemCommentRepository;
import com.trendizm.backend.item.application.port.out.ItemLikeRepository;
import com.trendizm.backend.item.application.port.out.external.ItemAdDisclosureRow;
import com.trendizm.backend.item.application.port.out.external.ItemPreviewRow;
import com.trendizm.backend.item.application.port.out.ItemQuestionLikeRepository;
import com.trendizm.backend.item.application.port.out.ItemUserBlockRepository;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.application.port.out.ItemUnlockRepository;
import com.trendizm.backend.item.application.port.out.external.ItemViewStore;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.entity.ItemUserBlock;
import com.trendizm.backend.item.domain.entity.ItemUnlock;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;
import com.trendizm.backend.item.domain.enums.ItemStatus;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.dto.command.UnlockPaymentCommand;
import com.trendizm.backend.point.application.port.PointService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemServiceImpl implements ItemService {

    /** 열람 가격 중 등록자에게 적립하는 비율(%). 지금은 전액 적립 (ERD item_unlocks 주석) */
    static final int EARN_RATE_PERCENT = 100;

    /** 탈퇴했거나 찾을 수 없는 회원의 닉네임 자리에 보여 줄 이름 */
    static final String UNKNOWN_AUTHOR = "탈퇴한 회원";

    /** 목록에서 질문마다 보여 줄 추천 아이템 미리보기 수 */
    static final int TOP_RECOMMENDATIONS = 5;

    private final ItemQuestionRepository questionRepository;
    private final ItemCommentRepository commentRepository;
    private final ItemCommentLikeRepository commentLikeRepository;
    private final ItemRepository itemRepository;
    private final ItemUnlockRepository unlockRepository;
    private final ItemLikeRepository itemLikeRepository;
    private final ItemQuestionLikeRepository questionLikeRepository;
    private final ItemUserBlockRepository blockRepository;
    private final ItemViewStore viewStore;
    private final MemberService memberService;
    private final PointService pointService;
    /** "내가 신고했는지"를 응답에 채울 때와, 숨긴 아이템의 신고를 닫을 때 쓴다. 호출 방향은 item → accuse만이다 */
    private final AccuseService accuseService;
    /** 작성자 알림용 이벤트. item은 notification을 모르고 이벤트만 발행한다(커밋된 뒤 notification이 받는다) */
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public PageResponse<ItemsResponse> getQuestions(ItemQuestionQuery query) {
        Page<ItemQuestion> questions = findPublicQuestions(query);
        return PageResponse.from(questions,
                summarizer(questions.getContent(), query.viewerId()).andThen(ItemsResponse::of));
    }

    @Override
    public List<ItemQuestionSummaryResponse> getPublicQuestions(List<Long> questionIds, Long viewerId) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        Map<Long, ItemQuestion> found = questionRepository.findByIdInAndStatus(questionIds, ItemQuestionStatus.PUBLIC)
                .stream().collect(Collectors.toMap(ItemQuestion::getId, Function.identity()));
        List<ItemQuestion> questions = questionIds.stream().distinct().map(found::get).filter(Objects::nonNull).toList();
        return questions.stream().map(summarizer(questions, viewerId)).toList();
    }

    /**
     * 목록 한 줄을 만드는 함수. 작성자·댓글 수·추천 수·미리보기를 주어진 글들에 대해 한 번에 묶어 조회해 둔다.
     * 댓글 수는 보는 사람 기준이다. 비로그인이면 아이템 댓글을 세지 않는다.
     */
    private Function<ItemQuestion, ItemQuestionSummaryResponse> summarizer(List<ItemQuestion> questions, Long viewerId) {
        return summarizer(questions, commentCounts(questions, viewerId));
    }

    private Map<Long, Long> commentCounts(List<ItemQuestion> questions, Long viewerId) {
        List<Long> questionIds = questions.stream().map(ItemQuestion::getId).toList();
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return toMap(commentRepository.countVisibleGroupByQuestionId(questionIds, viewerKey(viewerId)));
    }

    /** 목록 한 줄의 나머지(작성자·추천 수·미리보기)를 한 번에 묶어 조회해 둔다 */
    private Function<ItemQuestion, ItemQuestionSummaryResponse> summarizer(List<ItemQuestion> questions,
                                                                           Map<Long, Long> commentCounts) {
        List<Long> questionIds = questions.stream().map(ItemQuestion::getId).toList();
        Map<Long, Long> itemCounts = questionIds.isEmpty()
                ? Map.of() : toMap(itemRepository.countGroupByQuestionId(questionIds));
        Map<Long, String> authors = nicknames(questions.stream().map(ItemQuestion::getUserId).toList());
        Map<Long, List<ItemPreviewResponse>> previews = topRecommendations(questionIds);

        return question -> ItemQuestionSummaryResponse.from(question)
                .withAuthor(authors.get(question.getUserId()))
                .withCounts(commentCounts.getOrDefault(question.getId(), 0L),
                        itemCounts.getOrDefault(question.getId(), 0L))
                .withTopRecommendations(previews.getOrDefault(question.getId(), List.of()));
    }

    @Override
    @Transactional
    public ItemResponse getQuestion(Long questionId, Long viewerId) {
        getPublicQuestion(questionId);
        // 화면은 추천 아이템을 열거나 댓글을 쓴 뒤에도 이 조회를 다시 부른다. 로그인하지 않은 사람은 구분할 수 없어 매번 센다
        if (viewerId == null || viewStore.markViewed(questionId, viewerId)) {
            questionRepository.increaseViewCount(questionId);
        }
        // 오른 조회수로 응답하려고 다시 읽는다. 그사이 숨긴 글이면 없는 글로 본다
        return toResponse(getPublicQuestion(questionId), viewerId);
    }

    @Override
    public ItemAdjacentResponse getAdjacentQuestions(Long questionId) {
        getPublicQuestion(questionId);
        ItemQuestionLinkResponse previous = questionRepository
                .findFirstByStatusAndIdLessThanOrderByIdDesc(ItemQuestionStatus.PUBLIC, questionId)
                .map(ItemQuestionLinkResponse::from).orElse(null);
        ItemQuestionLinkResponse next = questionRepository
                .findFirstByStatusAndIdGreaterThanOrderByIdAsc(ItemQuestionStatus.PUBLIC, questionId)
                .map(ItemQuestionLinkResponse::from).orElse(null);
        return new ItemAdjacentResponse(previous, next);
    }

    @Override
    @Transactional
    public ItemsResponse.Create createQuestion(CreateItemQuestionCommand command) {
        ItemQuestionConditionsResponse conditions = command.conditions() == null
                ? ItemQuestionConditionsResponse.EMPTY : command.conditions();
        ItemQuestion question = questionRepository.save(ItemQuestion.create(
                command.userId(), command.subcategory(), command.title(), command.content(),
                conditions.style(), conditions.color(), conditions.feel(), conditions.material()));
        return ItemsResponse.Create.of(toResponse(question, command.userId()));
    }

    @Override
    @Transactional
    public Optional<Long> changeQuestionVisibility(Long questionId, boolean visible) {
        if (!visible) {
            // 신고를 먼저 닫는다(잠금 순서: 신고 → 대상, 자동 숨김과 같음). 글이 없으면 아래에서 예외로 롤백되어 신고는 그대로다
            accuseService.closeOpenAccuses(ItemQuestion.TABLE_NAME, questionId, "hidden");
        }
        ItemQuestion question = questionRepository.findByIdForUpdate(questionId)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_QUESTION_NOT_FOUND));
        boolean newlyHidden = !visible && question.isPublic();
        question.changeStatus(visible ? ItemQuestionStatus.PUBLIC : ItemQuestionStatus.HIDDEN);
        return newlyHidden ? Optional.of(question.getUserId()) : Optional.empty();
    }

    @Override
    @Transactional
    public Optional<Long> changeRecommendationVisibility(Long recommendationId, boolean visible) {
        if (!visible) {
            // 신고를 먼저 닫는다(잠금 순서: 신고 → 대상, 자동 숨김과 같음). 글이 없으면 아래에서 예외로 롤백되어 신고는 그대로다
            accuseService.closeOpenAccuses(Item.TABLE_NAME, recommendationId, "hidden");
        }
        Item item = itemRepository.findByIdForUpdate(recommendationId)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        boolean newlyHidden = !visible && item.isPublic();
        item.changeStatus(visible ? ItemStatus.PUBLIC : ItemStatus.HIDDEN);
        return newlyHidden ? Optional.of(item.getUserId()) : Optional.empty();
    }

    @Override
    public PageResponse<ItemCommentsResponse> getComments(Long questionId, Long viewerId, ItemCommentSort sort,
                                                          int page, int size) {
        getPublicQuestion(questionId);
        long viewerKey = viewerKey(viewerId);
        Page<ItemComment> comments = sort == ItemCommentSort.LIKES
                ? commentRepository.findVisibleCommentsOrderByLikes(questionId, viewerKey, PageRequest.of(page, size))
                : commentRepository.findVisibleComments(
                        questionId, viewerKey, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));

        List<ItemComment> replies = comments.isEmpty()
                ? List.of()
                : commentRepository.findVisibleReplies(comments.map(ItemComment::getId).getContent(), viewerKey);

        List<ItemComment> all = new ArrayList<>(comments.getContent());
        all.addAll(replies);
        Function<ItemComment, ItemCommentsResponse> toResponse = commentResponses(all, viewerId);

        Map<Long, List<ItemCommentsResponse>> repliesByParent = replies.stream()
                .collect(Collectors.groupingBy(ItemComment::getParentId, LinkedHashMap::new,
                        Collectors.mapping(toResponse, Collectors.toList())));

        return PageResponse.from(comments, comment -> toResponse.apply(comment)
                .withReplies(repliesByParent.getOrDefault(comment.getId(), List.of())));
    }

    @Override
    @Transactional
    public ItemCommentsResponse createComment(CreateItemCommentCommand command) {
        ItemQuestion question = getPublicQuestion(command.questionId());
        Long parentAuthorId = null;
        // 대댓글은 요청의 itemId를 쓰지 않고 부모 댓글의 아이템을 따른다
        Long itemId = command.parentId() == null ? command.itemId() : null;
        if (command.parentId() != null) {
            // 부모를 잠가서, 부모 삭제와 답글 작성이 겹쳐 삭제된 댓글에 답글이 달리는 것을 막는다
            ItemComment parent = commentRepository.findByIdForUpdate(command.parentId())
                    .filter(found -> found.getQuestionId().equals(command.questionId()))
                    .filter(found -> !found.isReply())
                    .filter(found -> !found.isDeleted())
                    .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_PARENT_COMMENT));
            parentAuthorId = parent.getUserId();
            itemId = parent.getItemId();
        }
        Item item = itemId == null ? null : commentableItem(command.questionId(), itemId, command.userId());
        ItemComment comment = commentRepository.save(ItemComment.create(
                command.questionId(), command.parentId(), itemId, command.userId(), command.content()));
        publishCommentAdded(question, comment, command.userId(), parentAuthorId, item);
        return commentResponses(List.of(comment), command.userId()).apply(comment);
    }

    /**
     * 이 질문 글의 공개 추천 아이템이고, 쓰는 회원이 열람했거나 등록한 경우만 댓글을 받는다.
     * 없거나 다른 글의 아이템이거나 숨긴 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND,
     * 열람하지도 등록하지도 않았으면 ITEM_COMMENT_ITEM_LOCKED.
     */
    private Item commentableItem(Long questionId, Long itemId, Long userId) {
        Item item = itemRepository.findById(itemId)
                .filter(found -> found.getQuestionId().equals(questionId))
                .filter(Item::isPublic)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        if (!canSeeItem(item, userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_COMMENT_ITEM_LOCKED);
        }
        return item;
    }

    /** 그 아이템을 열람했거나 등록한 회원 */
    private boolean canSeeItem(Item item, Long userId) {
        return item.isOwnedBy(userId) || unlockRepository.existsByItemIdAndUserId(item.getId(), userId);
    }

    /**
     * 댓글 알림을 보낼 사람을 고른다. 받는 사람이 댓글 쓴 회원을 차단했으면 그 사람에게는 알리지 않는다.
     * 추천 아이템 댓글이면 질문 작성자는 그 아이템을 볼 수 있을 때만 알리고, 새 댓글(대댓글 아님)은 아이템 등록자에게도 알린다.
     * 같은 사람에게는 알림이 하나다. 리스너가 질문 작성자 칸에는 새 댓글 알림, 부모 작성자 칸에는 답글 알림을 만든다.
     */
    private void publishCommentAdded(ItemQuestion question, ItemComment comment, Long commenterId,
                                     Long parentAuthorId, Item item) {
        Long questionAuthorToNotify = blocks(question.getUserId(), commenterId) ? null : question.getUserId();
        if (item != null && questionAuthorToNotify != null && !canSeeItem(item, questionAuthorToNotify)) {
            questionAuthorToNotify = null;
        }
        Long parentAuthorToNotify = parentAuthorId != null && blocks(parentAuthorId, commenterId)
                ? null : parentAuthorId;
        if (item != null && parentAuthorId == null) {
            Long ownerToNotify = blocks(item.getUserId(), commenterId) ? null : item.getUserId();
            if (ownerToNotify != null && !ownerToNotify.equals(questionAuthorToNotify)) {
                emitCommentAdded(question, comment, commenterId, ownerToNotify, null);
            }
        }
        if (questionAuthorToNotify != null || parentAuthorToNotify != null) {
            emitCommentAdded(question, comment, commenterId, questionAuthorToNotify, parentAuthorToNotify);
        }
    }

    private void emitCommentAdded(ItemQuestion question, ItemComment comment, Long commenterId,
                                  Long questionAuthorId, Long parentAuthorId) {
        eventPublisher.publishEvent(new ItemCommentAddedEvent(question.getId(), question.getTitle(),
                questionAuthorId, comment.getId(), commenterId, parentAuthorId));
    }

    /** 내용만 바꾸고 변경 감지로 저장한다 */
    @Override
    @Transactional
    public ItemsCommentResponse updateComment(UpdateItemCommentCommand command) {
        ItemComment comment = getOwnComment(command.commentId(), command.userId());
        comment.edit(command.content());
        // updated_at은 flush할 때 채워지므로, 응답에 새 수정 시각이 나가도록 먼저 반영한다
        commentRepository.flush();
        return commentResponses(List.of(comment), command.userId()).andThen(ItemsCommentResponse::of).apply(comment);
    }

    @Override
    @Transactional
    public void deleteComment(Long commentId, Long userId) {
        ItemComment comment = getOwnComment(commentId, userId);
        commentLikeRepository.deleteByCommentId(comment.getId());
        comment.markDeleted(LocalDateTime.now());
    }

    @Override
    @Transactional
    public void likeQuestion(Long questionId, Long userId) {
        ItemQuestion question = getPublicQuestion(questionId);
        if (question.getUserId().equals(userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_QUESTION_LIKE_OWN_QUESTION);
        }
        questionLikeRepository.insertIfAbsent(questionId, userId);
    }

    @Override
    @Transactional
    public void unlikeQuestion(Long questionId, Long userId) {
        questionLikeRepository.deleteByQuestionIdAndUserId(questionId, userId);
    }

    @Override
    @Transactional
    public void changeSolved(Long questionId, Long userId, boolean solved) {
        ItemQuestion question = questionRepository.findByIdForUpdate(questionId)
                .filter(ItemQuestion::isPublic)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_QUESTION_NOT_FOUND));
        if (!question.getUserId().equals(userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_SOLVE_FORBIDDEN);
        }
        if (solved) {
            question.markSolved(LocalDateTime.now());
        } else {
            question.unmarkSolved();
        }
    }

    @Override
    @Transactional
    public void blockQuestionAuthor(Long questionId, Long userId) {
        block(userId, getPublicQuestion(questionId).getUserId());
    }

    @Override
    @Transactional
    public void blockCommentAuthor(Long commentId, Long userId) {
        block(userId, getCommentVisibleTo(commentId, userId).getUserId());
    }

    @Override
    @Transactional
    public void blockRecommendationAuthor(Long recommendationId, Long userId) {
        Item item = itemRepository.findById(recommendationId)
                .filter(Item::isPublic)
                .filter(found -> isPublicQuestion(found.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        block(userId, item.getUserId());
    }

    @Override
    public List<ItemsBlocksResponse> getBlocks(Long userId) {
        List<ItemUserBlock> blocks = blockRepository.findByBlockerIdOrderByIdDesc(userId);
        Map<Long, String> names = nicknames(blocks.stream().map(ItemUserBlock::getBlockedId).toList());
        return blocks.stream()
                .map(block -> ItemsBlocksResponse.from(block).withNickname(names.get(block.getBlockedId())))
                .toList();
    }

    @Override
    @Transactional
    public void unblock(Long blockId, Long userId) {
        if (blockRepository.deleteByIdAndBlockerId(blockId, userId) == 0) {
            throw new BusinessException(ItemErrorCode.ITEM_BLOCK_NOT_FOUND);
        }
    }

    @Override
    @Transactional
    public void clearBlocks(Long userId) {
        blockRepository.deleteByBlockerId(userId);
    }

    @Override
    @Transactional
    public void likeComment(Long commentId, Long userId) {
        getCommentVisibleTo(commentId, userId);
        commentLikeRepository.insertIfAbsent(commentId, userId);
    }

    @Override
    @Transactional
    public void unlikeComment(Long commentId, Long userId) {
        commentLikeRepository.deleteByCommentIdAndUserId(commentId, userId);
    }

    @Override
    public PageResponse<ItemsUnlockedMeResponse> getMyUnlocks(Long userId, int page, int size) {
        Page<ItemUnlock> unlocks = unlockRepository.findByUserId(userId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        // 한 페이지의 아이템과 질문 글을 한 번에 읽는다(줄마다 조회하지 않게)
        List<Long> itemIds = unlocks.getContent().stream().map(ItemUnlock::getItemId).distinct().toList();
        Map<Long, Item> items = itemIds.isEmpty() ? Map.of() : itemRepository.findByIdIn(itemIds).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));
        List<Long> questionIds = items.values().stream().map(Item::getQuestionId).distinct().toList();
        Map<Long, ItemQuestion> questions = questionIds.isEmpty() ? Map.of()
                : questionRepository.findByIdIn(questionIds).stream()
                        .collect(Collectors.toMap(ItemQuestion::getId, Function.identity()));
        return PageResponse.from(unlocks, unlock -> {
            Item item = items.get(unlock.getItemId());
            return ItemsUnlockedMeResponse.from(unlock)
                    .withItem(item, item == null ? null : questions.get(item.getQuestionId()));
        });
    }

    @Override
    public List<ItemRecommendationsResponse> getRecommendations(Long questionId, Long viewerId) {
        getPublicQuestion(questionId);
        // 보는 사람이 차단한 회원의 추천은 뺀다
        Set<Long> blocked = blockedIds(viewerId);
        List<Item> items = itemRepository.findByQuestionIdAndStatusOrderByIdAsc(questionId, ItemStatus.PUBLIC).stream()
                .filter(item -> !blocked.contains(item.getUserId()))
                .toList();
        Map<Long, String> authors = nicknames(items.stream().map(Item::getUserId).toList());
        List<Long> itemIds = items.stream().map(Item::getId).toList();
        Set<Long> unlocked = viewerId == null || items.isEmpty()
                ? Set.of()
                : new HashSet<>(unlockRepository.findUnlockedItemIds(viewerId, itemIds));
        Map<Long, Long> likeCounts = items.isEmpty() ? Map.of() : toMap(itemLikeRepository.countGroupByItemId(itemIds));
        Set<Long> liked = viewerId == null || items.isEmpty()
                ? Set.of()
                : new HashSet<>(itemLikeRepository.findLikedItemIds(viewerId, itemIds));
        // 내 추천은 신고할 수 없으니 신고 여부 조회에서 뺀다
        List<Long> othersItemIds = items.stream()
                .filter(item -> !item.isOwnedBy(viewerId))
                .map(Item::getId)
                .toList();
        Set<Long> accused = accuseService.getAccusedTargetIds(Item.TABLE_NAME, othersItemIds, viewerId);
        return items.stream()
                .sorted(byLikesThenOldest(likeCounts))
                .map(item -> toResponse(item, authors.get(item.getUserId()), viewerId, unlocked.contains(item.getId()))
                        .withLikes(likeCounts.getOrDefault(item.getId(), 0L), liked.contains(item.getId()))
                        .withAccusedByMe(accused.contains(item.getId())))
                .toList();
    }

    @Override
    @Transactional
    public ItemsRecommendationUnlockResponse unlockRecommendation(Long recommendationId, Long userId) {
        Item item = itemRepository.findById(recommendationId)
                .filter(Item::isPublic)
                .filter(found -> isPublicQuestion(found.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        String author = nickname(item.getUserId());

        // 내가 등록한 아이템은 포인트 없이 처음부터 열려 있다 (팀 결정 11/18)
        if (item.isOwnedBy(userId)) {
            return toUnlockResponse(item, author, userId);
        }

        // 열람 기록을 없을 때만 넣는다. 0이면 이미 열람했거나, 같은 회원의 다른 요청이 먼저 결제를 끝낸 경우다
        int price = item.getUnlockPrice();
        boolean firstUnlock = unlockRepository.insertIfAbsent(item.getId(), userId, price) == 1;
        if (firstUnlock) {
            ItemUnlock unlock = unlockRepository.findByItemIdAndUserId(item.getId(), userId)
                    .orElseThrow(() -> new IllegalStateException("저장한 열람 기록을 찾을 수 없습니다."));
            // 포인트가 부족하면 예외가 나서 이 트랜잭션 전체(열람 기록 포함)가 롤백된다
            int earnAmount = price * EARN_RATE_PERCENT / 100;
            pointService.payForUnlock(new UnlockPaymentCommand(userId, item.getUserId(), unlock.getId(), price,
                    earnAmount));
            // 결제가 끝난 뒤에만 알린다. 롤백되면 커밋 뒤 받는 리스너도 불리지 않는다
            questionRepository.findById(item.getQuestionId()).ifPresent(question ->
                    eventPublisher.publishEvent(new ItemUnlockedEvent(question.getId(), question.getTitle(),
                            item.getId(), item.getUserId(), userId, earnAmount)));
        }
        return toUnlockResponse(item, author, userId);
    }

    @Override
    @Transactional
    public void likeRecommendation(Long recommendationId, Long userId) {
        Item item = itemRepository.findById(recommendationId)
                .filter(Item::isPublic)
                .filter(found -> isPublicQuestion(found.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        if (item.isOwnedBy(userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_LIKE_OWN_ITEM);
        }
        // 잠긴 아이템은 내용을 모르고 누르는 것이라, 열어 본 회원의 추천만 받는다
        if (!unlockRepository.existsByItemIdAndUserId(item.getId(), userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_LIKE_NOT_UNLOCKED);
        }
        itemLikeRepository.insertIfAbsent(item.getId(), userId);
    }

    @Override
    @Transactional
    public void unlikeRecommendation(Long recommendationId, Long userId) {
        itemLikeRepository.deleteByItemIdAndUserId(recommendationId, userId);
    }

    @Override
    @Transactional
    public void clearRecommenderProfile(Long userId) {
        itemRepository.findByUserId(userId).forEach(Item::clearTargetProfile);
    }

    @Override
    @Transactional
    public ItemRecommendationsResponse createRecommendation(CreateItemCommand command) {
        ItemQuestion question = getPublicQuestion(command.questionId());
        if (!ItemAdDisclosure.isValidSelection(command.adDisclosures())) {
            throw new BusinessException(ItemErrorCode.ITEM_AD_DISCLOSURE_CONFLICT);
        }
        // 등록자 연령대·성별을 등록할 때 복사해 둔다(잠긴 카드·캐러셀에 보인다). 답하지 않았거나 "선택 안 함"이면 null
        MemberProfileResponse profile = memberService.findProfiles(List.of(command.userId()))
                .getOrDefault(command.userId(), MemberProfileResponse.EMPTY);
        Item item = itemRepository.save(Item.create(command.questionId(), command.userId(), command.title(),
                command.seller(), command.price(), command.tags(), command.description(),
                command.imageUrl(), command.linkUrl(), command.adDisclosures(), profile.ageGroup(), profile.gender()));
        // 질문 작성자가 추천한 회원을 차단했으면 알리지 않는다(트렌드 아이템 차단)
        if (!blocks(question.getUserId(), command.userId())) {
            eventPublisher.publishEvent(new ItemRecommendationAddedEvent(question.getId(), question.getTitle(),
                    question.getUserId(), item.getId(), command.userId()));
        }
        return toResponse(item, nickname(command.userId()), command.userId(), false);
    }

    private Page<ItemQuestion> findPublicQuestions(ItemQuestionQuery query) {
        if (query.subcategory() != null && query.category() != null
                && query.subcategory().getCategory() != query.category()) {
            throw new BusinessException(ItemErrorCode.ITEM_CATEGORY_MISMATCH);
        }
        // 보는 사람이 차단한 회원의 글은 뺀다. 차단한 회원이 없으면 원래 쿼리를 쓴다(빈 NOT IN은 쿼리가 깨진다)
        Set<Long> blocked = blockedIds(query.viewerId());
        if (query.sort() == ItemQuestionSort.RECOMMENDATIONS || query.sort() == ItemQuestionSort.LIKES) {
            return findByCount(query, blocked);
        }
        Sort.Direction direction = query.sort() == ItemQuestionSort.OLDEST
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return findByIdOrder(query, blocked,
                PageRequest.of(query.page(), query.size(), Sort.by(direction, "id")));
    }

    /** 최신순·오래된 순. 정렬은 pageable의 id 방향이다 */
    private Page<ItemQuestion> findByIdOrder(ItemQuestionQuery query, Set<Long> blocked, Pageable pageable) {
        if (!blocked.isEmpty()) {
            if (query.subcategory() != null) {
                return questionRepository.findByStatusAndSubcategoryAndUserIdNotIn(
                        ItemQuestionStatus.PUBLIC, query.subcategory(), blocked, pageable);
            }
            if (query.category() != null) {
                return questionRepository.findByStatusAndCategoryAndUserIdNotIn(
                        ItemQuestionStatus.PUBLIC, query.category(), blocked, pageable);
            }
            return questionRepository.findByStatusAndUserIdNotIn(ItemQuestionStatus.PUBLIC, blocked, pageable);
        }
        if (query.subcategory() != null) {
            return questionRepository.findByStatusAndSubcategory(ItemQuestionStatus.PUBLIC, query.subcategory(), pageable);
        }
        if (query.category() != null) {
            return questionRepository.findByStatusAndCategory(ItemQuestionStatus.PUBLIC, query.category(), pageable);
        }
        return questionRepository.findByStatus(ItemQuestionStatus.PUBLIC, pageable);
    }

    /**
     * 추천 아이템 많은 순·좋아요 순. 수는 쿼리에서 한 번에 세고, pageable에는 정렬을 넣지 않는다
     * (정렬을 넣으면 쿼리의 순서 뒤에 붙는다).
     */
    private Page<ItemQuestion> findByCount(ItemQuestionQuery query, Set<Long> blocked) {
        Pageable pageable = PageRequest.of(query.page(), query.size());
        boolean likes = query.sort() == ItemQuestionSort.LIKES;
        if (!blocked.isEmpty()) {
            if (query.subcategory() != null) {
                return likes
                        ? questionRepository.findPublicBySubcategoryAndUserIdNotInOrderByLikeCount(
                                query.subcategory(), blocked, pageable)
                        : questionRepository.findPublicBySubcategoryAndUserIdNotInOrderByRecommendationCount(
                                query.subcategory(), blocked, pageable);
            }
            if (query.category() != null) {
                return likes
                        ? questionRepository.findPublicByCategoryAndUserIdNotInOrderByLikeCount(
                                query.category(), blocked, pageable)
                        : questionRepository.findPublicByCategoryAndUserIdNotInOrderByRecommendationCount(
                                query.category(), blocked, pageable);
            }
            return likes
                    ? questionRepository.findPublicByUserIdNotInOrderByLikeCount(blocked, pageable)
                    : questionRepository.findPublicByUserIdNotInOrderByRecommendationCount(blocked, pageable);
        }
        if (query.subcategory() != null) {
            return likes
                    ? questionRepository.findPublicBySubcategoryOrderByLikeCount(query.subcategory(), pageable)
                    : questionRepository.findPublicBySubcategoryOrderByRecommendationCount(query.subcategory(), pageable);
        }
        if (query.category() != null) {
            return likes
                    ? questionRepository.findPublicByCategoryOrderByLikeCount(query.category(), pageable)
                    : questionRepository.findPublicByCategoryOrderByRecommendationCount(query.category(), pageable);
        }
        return likes
                ? questionRepository.findPublicOrderByLikeCount(pageable)
                : questionRepository.findPublicOrderByRecommendationCount(pageable);
    }

    /** receiverId가 actorId를 차단했는지(알림을 보낼지 정할 때). 같은 회원이면 false */
    private boolean blocks(Long receiverId, Long actorId) {
        return !receiverId.equals(actorId) && blockRepository.existsByBlockerIdAndBlockedId(receiverId, actorId);
    }

    /** 이 회원이 차단한 회원 id. 비로그인이면 빈 집합 */
    private Set<Long> blockedIds(Long viewerId) {
        return viewerId == null ? Set.of() : new HashSet<>(blockRepository.findBlockedIds(viewerId));
    }

    /** 작성자를 차단한다. 나를 차단하려 하면 ITEM_BLOCK_SELF */
    private void block(Long userId, Long authorId) {
        if (authorId.equals(userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_BLOCK_SELF);
        }
        blockRepository.insertIfAbsent(userId, authorId);
    }

    private ItemQuestion getPublicQuestion(Long questionId) {
        return questionRepository.findById(questionId)
                .filter(ItemQuestion::isPublic)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_QUESTION_NOT_FOUND));
    }

    /**
     * 댓글을 잠가서 읽는다. 없거나, 삭제됐거나, 숨긴 질문 글의 댓글이면 ITEM_COMMENT_NOT_FOUND.
     * 수정·삭제·공감이 같은 댓글에서 겹치면 차례로 처리되어, 앞의 삭제가 끝난 뒤에는 삭제된 댓글로 보인다
     */
    private ItemComment getVisibleCommentForUpdate(Long commentId) {
        return commentRepository.findByIdForUpdate(commentId)
                .filter(comment -> !comment.isDeleted())
                .filter(comment -> isPublicQuestion(comment.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
    }

    /**
     * 목록에서 이 회원에게 보이는 댓글만 잠가서 읽는다(공감·작성자 차단용).
     * 추천 아이템 댓글인데 아이템이 숨김이거나, 이 회원이 열람하지도 등록하지도 않았으면 ITEM_COMMENT_NOT_FOUND.
     * 403을 주면 그 댓글이 있다는 것이 드러나므로 없는 댓글과 같게 답한다.
     * 수정·삭제(getOwnComment)는 이 검사를 하지 않는다. 아이템이 숨겨진 뒤에도 작성자가 자기 댓글을 지울 수 있게 하려고다
     */
    private ItemComment getCommentVisibleTo(Long commentId, Long userId) {
        ItemComment comment = getVisibleCommentForUpdate(commentId);
        if (comment.getItemId() != null && itemRepository.findById(comment.getItemId())
                .filter(Item::isPublic)
                .filter(item -> canSeeItem(item, userId))
                .isEmpty()) {
            throw new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND);
        }
        return comment;
    }

    private ItemComment getOwnComment(Long commentId, Long userId) {
        ItemComment comment = getVisibleCommentForUpdate(commentId);
        if (!comment.isWrittenBy(userId)) {
            throw new BusinessException(ItemErrorCode.ITEM_COMMENT_FORBIDDEN);
        }
        return comment;
    }

    private boolean isPublicQuestion(Long questionId) {
        return questionRepository.findById(questionId).map(ItemQuestion::isPublic).orElse(false);
    }

    /**
     * 질문 id → "추천해요" 많은 순 추천 아이템 미리보기 최대 TOP_RECOMMENDATIONS개.
     * 질문별 상위 몇 개만, 필요한 칼럼만 DB에서 고른다(아이템 전부와 설명·태그를 읽지 않는다)
     */
    private Map<Long, List<ItemPreviewResponse>> topRecommendations(List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        List<ItemPreviewRow> rows = itemRepository.findTopPreviews(questionIds, TOP_RECOMMENDATIONS);
        if (rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, ItemAdDisclosureRow> adDisclosures = itemRepository
                .findAdDisclosures(rows.stream().map(ItemPreviewRow::getId).toList()).stream()
                .collect(Collectors.toMap(ItemAdDisclosureRow::getId, Function.identity()));
        return rows.stream()
                .filter(row -> adDisclosures.containsKey(row.getId()))
                .collect(Collectors.groupingBy(ItemPreviewRow::getQuestionId, LinkedHashMap::new,
                        Collectors.mapping(row -> ItemPreviewResponse.from(row)
                                .withAdDisclosures(adDisclosures.get(row.getId()).getAdDisclosures()),
                                Collectors.toList())));
    }

    /** "추천해요" 많은 순, 같으면 먼저 등록한 순(id 오름차순) */
    private static Comparator<Item> byLikesThenOldest(Map<Long, Long> likeCounts) {
        return Comparator.<Item>comparingLong(item -> likeCounts.getOrDefault(item.getId(), 0L)).reversed()
                .thenComparing(Item::getId);
    }

    private ItemResponse toResponse(ItemQuestion question, Long viewerId) {
        boolean mine = question.getUserId().equals(viewerId);
        // 내 글은 신고할 수 없으니 신고 여부를 조회하지 않는다
        boolean accused = !mine && !accuseService.getAccusedTargetIds(
                ItemQuestion.TABLE_NAME, List.of(question.getId()), viewerId).isEmpty();
        return ItemResponse.from(question)
                .withAuthor(nickname(question.getUserId()))
                .withMine(mine)
                .withAccusedByMe(accused)
                .withLikes(questionLikeRepository.countByQuestionId(question.getId()),
                        viewerId != null && questionLikeRepository.existsByQuestionIdAndUserId(question.getId(), viewerId))
                .withAuthorBlocked(!mine && blockedIds(viewerId).contains(question.getUserId()))
                .withCounts(commentRepository.countVisibleByQuestionId(question.getId(), viewerKey(viewerId)),
                        itemRepository.countByQuestionIdAndStatus(question.getId(), ItemStatus.PUBLIC));
    }

    /** 등록자 본인과 열람한 회원에게만 열린 상태로 보여 준다 */
    private ItemRecommendationsResponse toResponse(Item item, String authorNickname, Long viewerId, boolean unlocked) {
        boolean mine = item.isOwnedBy(viewerId);
        ItemRecommendationsResponse response = ItemRecommendationsResponse.from(item).withAuthor(authorNickname).withMine(mine);
        return mine || unlocked ? response : response.lock();
    }

    /** 열람 응답. 내 아이템이거나 방금 열람해서 늘 열린 상태다 */
    private ItemsRecommendationUnlockResponse toUnlockResponse(Item item, String authorNickname, Long viewerId) {
        return ItemsRecommendationUnlockResponse.from(item).withAuthor(authorNickname).withMine(item.isOwnedBy(viewerId));
    }

    /** 댓글들을 응답으로 바꾸는 함수. 작성자 닉네임·공감 수·내가 공감했는지를 한 번에 조회해 둔다 */
    private Function<ItemComment, ItemCommentsResponse> commentResponses(Collection<ItemComment> comments, Long viewerId) {
        if (comments.isEmpty()) {
            return ItemCommentsResponse::from;
        }
        List<Long> commentIds = comments.stream().map(ItemComment::getId).toList();
        List<Long> itemIds = comments.stream().map(ItemComment::getItemId).filter(Objects::nonNull).distinct().toList();
        Map<Long, String> itemTitles = itemIds.isEmpty()
                ? Map.of()
                : itemRepository.findByIdIn(itemIds).stream()
                        .collect(Collectors.toMap(Item::getId, Item::getTitle));
        Map<Long, String> authors = nicknames(comments.stream().map(ItemComment::getUserId).toList());
        Map<Long, Long> likeCounts = toMap(commentLikeRepository.countGroupByCommentId(commentIds));
        Set<Long> likedByViewer = viewerId == null
                ? Set.of()
                : new HashSet<>(commentLikeRepository.findLikedCommentIds(viewerId, commentIds));
        // 내 댓글은 신고할 수 없으니 신고 여부 조회에서 뺀다
        List<Long> othersCommentIds = comments.stream()
                .filter(comment -> !comment.getUserId().equals(viewerId))
                .map(ItemComment::getId)
                .toList();
        Set<Long> accused = accuseService.getAccusedTargetIds(ItemComment.TABLE_NAME, othersCommentIds, viewerId);

        Set<Long> blocked = blockedIds(viewerId);

        return comment -> {
            ItemCommentsResponse response = ItemCommentsResponse.from(comment)
                    .withItemTitle(comment.getItemId() == null ? null : itemTitles.get(comment.getItemId()))
                    .withAuthor(authors.get(comment.getUserId()))
                    .withLikes(likeCounts.getOrDefault(comment.getId(), 0L), likedByViewer.contains(comment.getId()))
                    .withViewer(comment.getUserId().equals(viewerId), accused.contains(comment.getId()));
            // 보는 사람이 차단한 회원의 댓글은 자리만 남기고 가린다
            return blocked.contains(comment.getUserId()) ? response.hideBlockedAuthor() : response;
        };
    }

    /** 회원 id → 닉네임. 탈퇴했거나 없는 회원은 UNKNOWN_AUTHOR */
    private Map<Long, String> nicknames(Collection<Long> userIds) {
        Set<Long> ids = new HashSet<>(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, MemberResponse> members = memberService.getMembers(ids);
        return ids.stream().collect(Collectors.toMap(Function.identity(), id -> displayName(members.get(id))));
    }

    private String nickname(Long userId) {
        return nicknames(List.of(userId)).get(userId);
    }

    private static String displayName(MemberResponse member) {
        return member == null || member.withdrawn() ? UNKNOWN_AUTHOR : member.nickname();
    }

    /** 비로그인은 아이템 댓글을 볼 수 없다. 쿼리는 null 대신 없는 회원 id로 비교한다 */
    private static long viewerKey(Long viewerId) {
        return viewerId == null ? 0L : viewerId;
    }

    private static Map<Long, Long> toMap(List<CountByKey> counts) {
        return counts.stream().collect(Collectors.toMap(CountByKey::key, CountByKey::count));
    }

    @Override
    public long countComments(Long userId) {
        return commentRepository.countByUserIdAndDeletedAtIsNull(userId);
    }
}
