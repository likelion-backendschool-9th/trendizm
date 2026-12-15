package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminAccuseRecommendationResponse;
import com.trendizm.backend.admin.application.dto.AdminAccuseResponse;
import com.trendizm.backend.admin.application.dto.AdminAccusesResponse;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminAccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeAccuseCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 신고 내역. 여러 도메인의 신고를 한 목록으로 모아 대상 내용·닉네임을 붙인다 */
@SpringBootTest
@Transactional
class AdminAccuseServiceTest {

    private static final List<String> POSTS =
            List.of("memes", "meme-interpretations", "item-questions", "item-recommendations", "rating-reviews");
    private static final List<String> COMMENTS = List.of("meme-comments", "item-comments");

    @Autowired private AdminAccuseService adminAccuseService;
    @Autowired private AccuseService accuseService;
    @Autowired private MemberService memberService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private MemeCommentRepository memeCommentRepository;
    @Autowired private MemeAccuseService memeAccuseService;
    @Autowired private MemeInterpretationService memeInterpretationService;
    @Autowired private MemeCommentService memeCommentService;
    @Autowired private ItemService itemService;
    @Autowired private RatingService ratingService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;

    private Long writer;
    private Long reporter1;
    private Long reporter2;
    private Long reporter3;
    private Meme meme;
    private MemeInterpretation opinion;
    private MemeComment memeComment;
    private Long questionId;
    private Long itemCommentId;
    private Long contentId;
    private Long reviewId;

    /** writer가 밈 문서·의견·댓글, 질문 글·댓글, 평점 후기를 하나씩 썼다 */
    @BeforeEach
    void setUp() {
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        reporter1 = memberService.register(new RegisterMemberCommand("r1@test.com", "encoded", "신고자1", false));
        reporter2 = memberService.register(new RegisterMemberCommand("r2@test.com", "encoded", "신고자2", false));
        reporter3 = memberService.register(new RegisterMemberCommand("r3@test.com", "encoded", "신고자3", false));
        meme = memeRepository.save(Meme.create("TMI", writer, "https://youtu.be/tmi01", "TMI 뜻"));
        opinion = interpretationRepository.save(
                MemeInterpretation.create(meme.getId(), writer, "너무 많은 정보", "설명"));
        memeComment = memeCommentRepository.save(MemeComment.create(opinion.getId(), null, writer, "밈 댓글"));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        itemCommentId = itemService.createComment(new CreateItemCommentCommand(questionId, null, writer, "아이템 댓글")).id();
        contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "여름의 끝에서", null, null, null, null, null)).id();
        reviewId = ratingService.saveReview(new SaveRatingReviewCommand(contentId, writer, Sentiment.DISLIKE, 1,
                "전개가 너무 느려요", "본문", null, null)).review().id();
    }

    private void accuse(String target, Long targetId, Long userId, String reason) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(target, targetId, null, userId, reason,
                reason.equals("etc") ? "기타 사유" : null));
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("게시물 전체: 여러 도메인의 대상을 신고 많은 순으로 한 목록에 담고, 종류·제목·속한 곳·작성자 닉네임을 붙인다")
    void 게시물_전체() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "hate");
        accuse(Meme.TABLE_NAME, meme.getId(), reporter2, "hate");
        accuse(Meme.TABLE_NAME, meme.getId(), reporter3, "etc");
        accuse(ItemQuestion.TABLE_NAME, questionId, reporter1, "ad");
        accuse(ItemQuestion.TABLE_NAME, questionId, reporter2, "ad");
        accuse(Rating.TABLE_NAME, reviewId, reporter1, "false_info");
        accuse(MemeComment.TABLE_NAME, memeComment.getId(), reporter1, "hate");

        PageResponse<AdminAccusesResponse> page = adminAccuseService.getAccuses(POSTS, "open", 90, 0, 20);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(AdminAccusesResponse::type)
                .containsExactly("memes", "item-questions", "rating-reviews");
        AdminAccusesResponse memeCard = page.content().get(0);
        assertThat(memeCard.typeLabel()).isEqualTo("밈 문서");
        assertThat(memeCard.count()).isEqualTo(3);
        assertThat(memeCard.reasonCounts()).containsExactly(Map.entry("hate", 2L), Map.entry("etc", 1L));
        assertThat(memeCard.title()).isEqualTo("TMI 뜻");
        assertThat(memeCard.contextTitle()).isEqualTo(meme.getWord());
        assertThat(memeCard.contextUrl()).isEqualTo(meme.getSourceUrl());
        assertThat(memeCard.status()).isEqualTo("public");
        assertThat(memeCard.authorNickname()).isEqualTo("작성자");
        assertThat(memeCard.closeAction()).isNull();
        AdminAccusesResponse question = page.content().get(1);
        assertThat(question.title()).isEqualTo("양말 추천해주세요");
        assertThat(question.contextId()).isEqualTo(questionId);
        AdminAccusesResponse review = page.content().get(2);
        assertThat(review.title()).isEqualTo("전개가 너무 느려요");
        assertThat(review.contextTitle()).isEqualTo("여름의 끝에서");
    }

    @Test
    @DisplayName("신고 당시 글: 작성자가 밈 댓글을 고쳐도 신고마다 그때의 글이 남고, 목록은 지금 글과 '신고 후 수정됨'을 준다")
    void 신고_당시_글_댓글() {
        Long commentId = memeComment.getId();
        memeAccuseService.accuseComment(new CreateMemeAccuseCommand(commentId, reporter1, "hate", null));
        assertThat(commentCard().editedAfterAccuse()).isFalse();

        memeCommentService.updateComment(new UpdateMemeCommentCommand(commentId, writer, "고친 댓글"));
        memeAccuseService.accuseComment(new CreateMemeAccuseCommand(commentId, reporter2, "hate", null));

        assertThat(adminAccuseService.getAccuseDetails("meme-comments", commentId, "open"))
                .extracting(AdminAccuseResponse::reporterId, AdminAccuseResponse::targetContent)
                .containsExactlyInAnyOrder(tuple(reporter1, "밈 댓글"), tuple(reporter2, "고친 댓글"));
        assertThat(commentCard().text()).isEqualTo("고친 댓글");
        assertThat(commentCard().editedAfterAccuse()).isTrue();

        memeCommentService.deleteComment(commentId, writer);
        assertThat(commentCard().status()).isEqualTo("deleted");
        assertThat(commentCard().editedAfterAccuse()).isFalse();
        assertThat(adminAccuseService.getAccuseDetails("meme-comments", commentId, "open"))
                .extracting(AdminAccuseResponse::targetContent).contains("밈 댓글");
    }

    private AdminAccusesResponse commentCard() {
        return adminAccuseService.getAccuses(List.of("meme-comments"), "open", 90, 0, 20).content().get(0);
    }

    @Test
    @DisplayName("신고 당시 글: 밈 의견은 목록의 지금 글과 같은 모양(뜻, 빈 줄, 설명)으로 남기고, 고칠 수 없는 문서는 남기지 않는다")
    void 신고_당시_글_의견_문서() {
        memeAccuseService.accuseInterpretation(new CreateMemeAccuseCommand(opinion.getId(), reporter1, "hate", null));
        memeAccuseService.accuseMeme(new CreateMemeAccuseCommand(meme.getId(), reporter1, "hate", null));

        String text = adminAccuseService.getAccuses(List.of("meme-interpretations"), "open", 90, 0, 20).content().get(0).text();
        assertThat(text).isEqualTo("너무 많은 정보\n\n설명");
        assertThat(adminAccuseService.getAccuseDetails("meme-interpretations", opinion.getId(), "open"))
                .extracting(AdminAccuseResponse::targetContent).containsExactly(text);
        assertThat(adminAccuseService.getAccuseDetails("memes", meme.getId(), "open"))
                .extracting(AdminAccuseResponse::targetContent).containsOnlyNulls();
    }

    @Test
    @DisplayName("신고 당시 글: 작성자가 밈 의견을 고치면 신고 당시 글이 남고, 목록은 지금 글과 '신고 후 수정됨'을 준다")
    void 신고_당시_글_의견_수정() {
        Long id = opinion.getId();
        memeAccuseService.accuseInterpretation(new CreateMemeAccuseCommand(id, reporter1, "hate", null));
        assertThat(opinionCard().editedAfterAccuse()).isFalse();
        memeInterpretationService.updateInterpretation(new UpdateMemeInterpretationCommand(id, writer, "고친 뜻", "설명"));
        assertThat(opinionCard().editedAfterAccuse()).isTrue();
        assertThat(opinionCard().text()).isEqualTo("고친 뜻\n\n설명");
        assertThat(adminAccuseService.getAccuseDetails("meme-interpretations", id, "open"))
                .extracting(AdminAccuseResponse::targetContent).containsExactly("너무 많은 정보\n\n설명");
    }

    private AdminAccusesResponse opinionCard() {
        return adminAccuseService.getAccuses(List.of("meme-interpretations"), "open", 90, 0, 20).content().get(0);
    }

    @Test
    @DisplayName("추천 아이템: 잠겨 있거나 숨긴 아이템도 판매처·링크·이미지·광고 표시를 준다. 다른 종류는 recommendation이 null")
    void 추천_아이템_내용() {
        Long itemId = itemService.createRecommendation(new CreateItemCommand(questionId, writer, "울 양말", "무신사", null,
                List.of(), "설명", "https://img.example.com/1.png", "https://shop.example.com/1",
                List.of(ItemAdDisclosure.NONE))).id();
        accuse(Item.TABLE_NAME, itemId, reporter1, "ad");
        accuse(ItemQuestion.TABLE_NAME, questionId, reporter1, "ad");
        itemService.changeRecommendationVisibility(itemId, false);
        accuse(Item.TABLE_NAME, itemId, reporter2, "ad");

        List<AdminAccusesResponse> cards = adminAccuseService.getAccuses(POSTS, "open", 90, 0, 20).content();

        AdminAccusesResponse item = cards.stream().filter(card -> card.type().equals("item-recommendations"))
                .findFirst().orElseThrow();
        assertThat(item.status()).isEqualTo("hidden");
        assertThat(item.recommendation()).isEqualTo(new AdminAccuseRecommendationResponse("무신사", "https://shop.example.com/1",
                "https://img.example.com/1.png", List.of("none")));
        assertThat(cards.stream().filter(card -> card.type().equals("item-questions")).findFirst().orElseThrow()
                .recommendation()).isNull();
    }

    @Test
    @DisplayName("질문 글을 숨기면 그 글과 거기 달린 추천 아이템·댓글의 contextHidden이 true다. 공개면 false")
    void 숨긴_질문_글() {
        Long itemId = itemService.createRecommendation(new CreateItemCommand(questionId, writer, "울 양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        accuse(Item.TABLE_NAME, itemId, reporter1, "ad");
        accuse(ItemComment.TABLE_NAME, itemCommentId, reporter1, "ad");
        List<String> types = List.of("item-recommendations", "item-comments");

        assertThat(adminAccuseService.getAccuses(types, "open", 90, 0, 20).content())
                .extracting(AdminAccusesResponse::contextHidden).containsExactly(false, false);

        accuse(ItemQuestion.TABLE_NAME, questionId, reporter1, "ad");
        itemService.changeQuestionVisibility(questionId, false);

        assertThat(adminAccuseService.getAccuses(types, "open", 90, 0, 20).content())
                .extracting(AdminAccusesResponse::contextHidden).containsExactly(true, true);
        assertThat(adminAccuseService.getAccuses(List.of("item-questions"), "closed", 90, 0, 20).content())
                .extracting(AdminAccusesResponse::contextHidden).containsExactly(true);
    }

    @Test
    @DisplayName("평점 후기: 작성자가 쓴 경고문을 준다. 가리지 않은 후기면 null")
    void 후기_경고문() {
        Long warned = ratingService.saveReview(new SaveRatingReviewCommand(contentId, reporter3, Sentiment.LIKE, 5,
                "제목", "본문", null, "12화 결말 포함")).review().id();
        accuse(Rating.TABLE_NAME, warned, reporter1, "hate");
        accuse(Rating.TABLE_NAME, reviewId, reporter1, "hate");

        assertThat(adminAccuseService.getAccuses(List.of("rating-reviews"), "open", 90, 0, 20).content())
                .extracting(AdminAccusesResponse::targetId, AdminAccusesResponse::warning)
                .containsExactlyInAnyOrder(tuple(warned, "12화 결말 포함"), tuple(reviewId, null));
    }

    @Test
    @DisplayName("댓글 탭: 밈 댓글은 속한 문서, 아이템 댓글은 속한 질문 글을 붙이고 제목은 없다")
    void 댓글_탭() {
        accuse(MemeComment.TABLE_NAME, memeComment.getId(), reporter1, "hate");
        accuse(MemeComment.TABLE_NAME, memeComment.getId(), reporter2, "hate");
        accuse(ItemComment.TABLE_NAME, itemCommentId, reporter1, "ad");

        List<AdminAccusesResponse> cards = adminAccuseService.getAccuses(COMMENTS, "open", 90, 0, 20).content();

        assertThat(cards).extracting(AdminAccusesResponse::type).containsExactly("meme-comments", "item-comments");
        assertThat(cards).extracting(AdminAccusesResponse::text).containsExactly("밈 댓글", "아이템 댓글");
        assertThat(cards).extracting(AdminAccusesResponse::title).containsOnlyNulls();
        assertThat(cards).extracting(AdminAccusesResponse::contextTitle)
                .containsExactly(meme.getWord(), "양말 추천해주세요");
    }

    @Test
    @DisplayName("후기가 첫 신고보다 늦게 고쳐졌으면 editedAfterAccuse가 true다")
    void 신고_후_수정() {
        accuse(Rating.TABLE_NAME, reviewId, reporter1, "hate");
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE target = ?",
                LocalDateTime.of(2026, 11, 1, 9, 0), Rating.TABLE_NAME);
        jdbcTemplate.update("UPDATE ratings SET updated_at = ? WHERE id = ?", LocalDateTime.of(2026, 10, 1, 9, 0), reviewId);
        entityManager.clear();

        assertThat(adminAccuseService.getAccuses(List.of("rating-reviews"), "open", 90, 0, 20).content().get(0)
                .editedAfterAccuse()).isFalse();

        jdbcTemplate.update("UPDATE ratings SET updated_at = ? WHERE id = ?", LocalDateTime.of(2026, 11, 2, 9, 0), reviewId);
        entityManager.clear();

        AdminAccusesResponse edited = adminAccuseService.getAccuses(List.of("rating-reviews"), "open", 90, 0, 20).content().get(0);
        assertThat(edited.editedAfterAccuse()).isTrue();
    }

    @Test
    @DisplayName("신고 → 수정 → 다시 신고여도 editedAfterAccuse가 true다(마지막 신고가 아니라 첫 신고와 비교)")
    void 신고_사이에_수정() {
        accuse(Rating.TABLE_NAME, reviewId, reporter1, "hate");
        accuse(Rating.TABLE_NAME, reviewId, reporter2, "hate");
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE user_id = ?", LocalDateTime.of(2026, 11, 1, 10, 0), reporter1);
        jdbcTemplate.update("UPDATE ratings SET updated_at = ? WHERE id = ?", LocalDateTime.of(2026, 11, 1, 10, 5), reviewId);
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE user_id = ?", LocalDateTime.of(2026, 11, 1, 10, 10), reporter2);
        entityManager.clear();

        assertThat(adminAccuseService.getAccuses(List.of("rating-reviews"), "open", 90, 0, 20).content().get(0)
                .editedAfterAccuse()).isTrue();
    }

    @Test
    @DisplayName("아이템 댓글도 첫 신고보다 늦게 고쳐졌으면 editedAfterAccuse가 true다")
    void 신고_후_댓글_수정() {
        accuse(ItemComment.TABLE_NAME, itemCommentId, reporter1, "hate");
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE target = ?",
                LocalDateTime.of(2026, 11, 1, 9, 0), ItemComment.TABLE_NAME);
        for (int day : new int[] {1, 2}) {
            jdbcTemplate.update("UPDATE item_comments SET updated_at = ? WHERE id = ?",
                    LocalDateTime.of(2026, 11, day, 8, 0), itemCommentId);
            entityManager.clear();

            assertThat(adminAccuseService.getAccuses(List.of("item-comments"), "open", 90, 0, 20).content().get(0)
                    .editedAfterAccuse()).isEqualTo(day == 2);
        }
    }

    @Test
    @DisplayName("처리됨 보기: 처리된 대상과 마지막 처리 결과·처리된 신고 수를 준다. 대기 목록에서는 빠진다")
    void 처리됨() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "hate");
        accuse(ItemQuestion.TABLE_NAME, questionId, reporter1, "ad");
        accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "hidden");

        List<AdminAccusesResponse> closed = adminAccuseService.getAccuses(POSTS, "closed", 90, 0, 20).content();

        assertThat(closed).extracting(AdminAccusesResponse::type).containsExactly("memes");
        assertThat(closed.get(0).closeAction()).isEqualTo("hidden");
        assertThat(closed.get(0).count()).isEqualTo(1);
        assertThat(adminAccuseService.getAccuses(POSTS, " OPEN ", 90, 0, 20).content())
                .extracting(AdminAccusesResponse::type).containsExactly("item-questions");
    }

    @Test
    @DisplayName("처리됨 보기는 최근 days일 안에 처리된 대상만 준다. 처리 대기 보기는 days와 상관없다")
    void 처리됨_기간() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "hate");
        accuse(ItemQuestion.TABLE_NAME, questionId, reporter1, "ad");
        accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "hidden");
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET closed_at = ? WHERE target = ?",
                LocalDateTime.now().minusDays(91), Meme.TABLE_NAME);
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE target = ?",
                LocalDateTime.now().minusDays(91), ItemQuestion.TABLE_NAME);
        entityManager.clear();

        assertThat(adminAccuseService.getAccuses(POSTS, "closed", 90, 0, 20).totalElements()).isZero();
        assertThat(adminAccuseService.getAccuses(POSTS, "closed", 92, 0, 20).totalElements()).isEqualTo(1);
        assertThat(adminAccuseService.getAccuses(POSTS, "open", 90, 0, 20).totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("신고 내용: 신고 한 건씩 신고자 닉네임과 함께 오래된 순으로 준다. 찾을 수 없는 회원은 \"탈퇴한 회원\"")
    void 신고_내용() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "etc");
        accuse(Meme.TABLE_NAME, meme.getId(), 999_999L, "hate");

        List<AdminAccuseResponse> details = adminAccuseService.getAccuseDetails("memes", meme.getId(), "open");

        assertThat(details).extracting(AdminAccuseResponse::reporterNickname).containsExactly("신고자1", "탈퇴한 회원");
        assertThat(details.get(0).reason()).isEqualTo("etc");
        assertThat(details.get(0).description()).isEqualTo("기타 사유");
        assertThat(adminAccuseService.getAccuseDetails("memes", meme.getId(), "closed")).isEmpty();
    }

    @Test
    @DisplayName("기각하면 대상은 그대로 두고 대기 신고를 기각으로 닫는다. 대기 신고가 없으면 ADMIN_ACCUSE_NOT_FOUND")
    void 기각() {
        accuse(ItemComment.TABLE_NAME, itemCommentId, reporter1, "hate");

        adminAccuseService.dismiss("item-comments", itemCommentId);

        List<AdminAccuseResponse> closed = adminAccuseService.getAccuseDetails("item-comments", itemCommentId, "closed");
        assertThat(closed).extracting(AdminAccuseResponse::closeAction).containsExactly("dismissed");
        assertThat(itemService.getComments(questionId, reporter1, 0, 20).content()).hasSize(1);
        assertError(() -> adminAccuseService.dismiss("item-comments", itemCommentId), AdminErrorCode.ADMIN_ACCUSE_NOT_FOUND);
        assertError(() -> adminAccuseService.dismiss("memes", itemCommentId), AdminErrorCode.ADMIN_ACCUSE_NOT_FOUND);
    }

    @Test
    @DisplayName("자동 숨김 확정은 숨긴 글의 AUTO_HIDDEN을 HIDDEN으로 바꾼다. 글 상태는 그대로고, 없으면 ADMIN_ACCUSE_NOT_AUTO_HIDDEN")
    void 자동_숨김_확정() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "hate");
        accuse(Meme.TABLE_NAME, meme.getId(), reporter2, "ad");
        accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "auto_hidden");
        meme.hide();
        entityManager.flush();

        adminAccuseService.confirmAutoHide("memes", meme.getId());

        List<AdminAccuseResponse> closed = adminAccuseService.getAccuseDetails("memes", meme.getId(), "closed");
        assertThat(closed).extracting(AdminAccuseResponse::closeAction).containsExactly("hidden", "hidden");
        AdminAccusesResponse card = adminAccuseService.getAccuses(List.of("memes"), "closed", 90, 0, 20).content().get(0);
        assertThat(card.closeAction()).isEqualTo("hidden");
        assertThat(card.status()).isEqualTo("hidden");
        assertError(() -> adminAccuseService.confirmAutoHide("memes", meme.getId()),
                AdminErrorCode.ADMIN_ACCUSE_NOT_AUTO_HIDDEN);
        assertError(() -> adminAccuseService.confirmAutoHide("nope", meme.getId()),
                AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
    }

    @Test
    @DisplayName("자동 숨김 확정: 그사이 숨김을 풀었거나 글이 없으면 ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN이고 신고는 그대로다")
    void 자동_숨김_확정_숨김_아님() {
        accuse(Meme.TABLE_NAME, meme.getId(), reporter1, "hate");
        accuseService.closeOpenAccuses(Meme.TABLE_NAME, meme.getId(), "auto_hidden");

        assertError(() -> adminAccuseService.confirmAutoHide("memes", meme.getId()),
                AdminErrorCode.ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN);
        assertError(() -> adminAccuseService.confirmAutoHide("memes", -1L),
                AdminErrorCode.ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN);
        assertThat(adminAccuseService.getAccuseDetails("memes", meme.getId(), "closed"))
                .extracting(AdminAccuseResponse::closeAction).containsExactly("auto_hidden");
    }

    @Test
    @DisplayName("대상 행을 찾지 못하면 신고 정보만 채우고 대상 내용은 null이다")
    void 대상_없음() {
        accuse(Meme.TABLE_NAME, -1L, reporter1, "hate");

        AdminAccusesResponse card = adminAccuseService.getAccuses(List.of("memes"), "open", 90, 0, 20).content().get(0);

        assertThat(card.count()).isEqualTo(1);
        assertThat(card.title()).isNull();
        assertThat(card.authorNickname()).isNull();
    }

    @Test
    @DisplayName("종류가 없거나 잘못되면 ADMIN_INVALID_ACCUSE_TYPE, 상태가 open·closed가 아니면 ADMIN_INVALID_ACCUSE_STATUS")
    void 잘못된_요청() {
        assertError(() -> adminAccuseService.getAccuses(List.of(), "open", 90, 0, 20), AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
        assertError(() -> adminAccuseService.getAccuses(List.of("memes", "meme_comments"), "open", 90, 0, 20),
                AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
        assertError(() -> adminAccuseService.getAccuses(List.of("memes"), "all", 90, 0, 20),
                AdminErrorCode.ADMIN_INVALID_ACCUSE_STATUS);
        assertError(() -> adminAccuseService.getAccuseDetails("items", 1L, "open"), AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
        assertError(() -> adminAccuseService.dismiss(null, 1L), AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
    }
}
