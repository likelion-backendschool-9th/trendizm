package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesCountsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesResponse;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemQuestionStatus;
import com.trendizm.backend.item.domain.enums.ItemStatus;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.lookup.application.port.out.MemeCommentRepository;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeComment;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.domain.enums.RatingContentVisibility;
import com.trendizm.backend.rating.domain.enums.RatingStatus;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 회원 활동 목록. 개수 쿼리(countGroupByUserId)는 바꾸지 않고 그 조건과 목록이 같은지 본다 */
@SpringBootTest
@Transactional
class AdminMemberActivityServiceTest {

    @Autowired private AdminMemberService adminMemberService;
    @Autowired private MemeAdminService memeAdminService;
    @Autowired private MemberService memberService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private MemeCommentRepository memeCommentRepository;
    @Autowired private ItemService itemService;
    @Autowired private ItemQuestionRepository questionRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private RatingService ratingService;
    @Autowired private RatingRepository ratingRepository;
    @Autowired private RatingContentRepository contentRepository;
    @Autowired private EntityManager entityManager;

    private Long register(String email) {
        return memberService.register(new RegisterMemberCommand(email, "encoded", email, false));
    }

    @Test
    @DisplayName("종류마다 개수와 목록 수가 같고, 숨긴 글은 들어가며 지운 글은 빠진다. 대상이 숨으면 openable이 아니다")
    void 조건과_열리는지() {
        Long other = register("other-act@test.com");
        Long writer = register("writer-act@test.com");
        Meme openMeme = memeRepository.save(Meme.create("공개밈", other, "https://youtu.be/open249", null));
        Meme hiddenMeme = memeRepository.save(Meme.create("숨김밈", other, "https://youtu.be/hide249", null));
        hiddenMeme.hide();
        Meme warnedMeme = memeRepository.save(Meme.create("경고밈", other, "https://youtu.be/warn249", null));
        warnedMeme.warn();

        MemeInterpretation openOpinion = interpretationRepository.save(
                MemeInterpretation.create(openMeme.getId(), writer, "공개 뜻", "공개 본문"));
        MemeInterpretation hiddenOpinion = interpretationRepository.save(
                MemeInterpretation.create(openMeme.getId(), writer, "숨긴 뜻", "숨긴 본문"));
        hiddenOpinion.hide();
        interpretationRepository.save(MemeInterpretation.create(hiddenMeme.getId(), writer, "대상숨김 뜻", "대상숨김 본문"));
        interpretationRepository.save(MemeInterpretation.create(warnedMeme.getId(), writer, "경고 뜻", "경고 본문"));
        interpretationRepository.save(MemeInterpretation.create(openMeme.getId(), writer, "지운 뜻", "지운 본문")).markDeleted(
                java.time.LocalDateTime.now());

        MemeComment comment = memeCommentRepository.save(MemeComment.create(openOpinion.getId(), null, writer, "댓글"));
        memeCommentRepository.save(MemeComment.create(openOpinion.getId(), comment.getId(), writer, "대댓글"));
        memeCommentRepository.save(MemeComment.create(openOpinion.getId(), null, writer, "지운 댓글")).markDeleted();
        memeCommentRepository.save(MemeComment.create(hiddenOpinion.getId(), null, writer, "숨긴의견 댓글"));
        MemeInterpretation onHiddenMeme = interpretationRepository.save(
                MemeInterpretation.create(hiddenMeme.getId(), other, "남의 뜻", "남의 본문"));
        memeCommentRepository.save(MemeComment.create(onHiddenMeme.getId(), null, writer, "숨김문서 댓글"));

        Long openQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "공개 질문", "공개 질문 본문")).id();
        Long hiddenQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "숨긴 질문", "숨긴 질문 본문")).id();
        itemService.createRecommendation(new CreateItemCommand(openQuestion, writer, "공개 양말", null, null,
                List.of(), "공개 설명", null, null, List.of(ItemAdDisclosure.NONE)));
        Long hiddenItem = itemService.createRecommendation(new CreateItemCommand(openQuestion, writer, "숨긴 양말", null, null,
                List.of(), "숨긴 설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        itemService.createRecommendation(new CreateItemCommand(hiddenQuestion, writer, "숨긴질문의 양말", null, null,
                List.of(), "질문숨김 설명", null, null, List.of(ItemAdDisclosure.NONE)));
        itemService.createComment(new CreateItemCommentCommand(openQuestion, null, writer, "아이템 댓글"));
        Long replyParent = itemService.createComment(new CreateItemCommentCommand(openQuestion, null, writer, "부모 댓글")).id();
        itemService.createComment(new CreateItemCommentCommand(openQuestion, replyParent, writer, "아이템 대댓글"));
        Long deleted = itemService.createComment(new CreateItemCommentCommand(openQuestion, null, writer, "지울 댓글")).id();
        itemService.deleteComment(deleted, writer);
        itemService.createComment(new CreateItemCommentCommand(hiddenQuestion, null, writer, "숨긴질문 댓글"));
        questionRepository.findById(hiddenQuestion).orElseThrow().changeStatus(ItemQuestionStatus.HIDDEN);
        itemRepository.findById(hiddenItem).orElseThrow().changeStatus(ItemStatus.HIDDEN);

        Long openContent = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "공개 콘텐츠", null, null, null, null, null)).id();
        Long hiddenContent = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "숨긴 콘텐츠", null, null, null, null, null)).id();
        Long openReview = ratingService.saveReview(new SaveRatingReviewCommand(openContent, writer, Sentiment.LIKE, 5,
                "공개 후기", "공개 후기 본문", null, null)).review().id();
        Long hiddenContentReview = ratingService.saveReview(new SaveRatingReviewCommand(hiddenContent, writer, Sentiment.DISLIKE,
                2, "콘텐츠숨김 후기", "콘텐츠숨김 본문", null, null)).review().id();
        Long writerHiddenReview = ratingService.saveReview(new SaveRatingReviewCommand(
                ratingService.registerContent(new RegisterRatingContentCommand("movie", "ongoing", "후기숨김 콘텐츠",
                        null, null, null, null, null)).id(),
                writer, Sentiment.LIKE, 3, "숨긴 후기", "숨긴 후기 본문", null, null)).review().id();
        contentRepository.findById(hiddenContent).orElseThrow().changeVisibility(RatingContentVisibility.HIDDEN);
        ratingRepository.updateStatus(writerHiddenReview, RatingStatus.HIDDEN);

        AdminMemberActivitiesCountsResponse counts = adminMemberService.getActivityCounts(writer);
        assertThat(counts).isEqualTo(new AdminMemberActivitiesCountsResponse(4, 4, 2, 3, 4, 3));
        assertThat(adminMemberService.getActivities(writer, "meme-opinion", 0, 10).totalElements()).isEqualTo(4);
        assertThat(adminMemberService.getActivities(writer, "meme-comment", 0, 10).totalElements()).isEqualTo(4);
        assertThat(adminMemberService.getActivities(writer, "item-question", 0, 10).totalElements()).isEqualTo(2);
        assertThat(adminMemberService.getActivities(writer, "item-recommendation", 0, 10).totalElements()).isEqualTo(3);
        assertThat(adminMemberService.getActivities(writer, "item-comment", 0, 10).totalElements()).isEqualTo(4);
        assertThat(adminMemberService.getActivities(writer, "rating-review", 0, 10).totalElements()).isEqualTo(3);

        PageResponse<AdminMemberActivitiesResponse> opinions = adminMemberService.getActivities(writer, "meme-opinion", 0, 10);
        assertThat(opinions.content()).extracting(AdminMemberActivitiesResponse::title, AdminMemberActivitiesResponse::hidden,
                        AdminMemberActivitiesResponse::openable, AdminMemberActivitiesResponse::targetName)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("공개 뜻", false, true, "공개밈"),
                        org.assertj.core.groups.Tuple.tuple("숨긴 뜻", true, false, "공개밈"),
                        org.assertj.core.groups.Tuple.tuple("대상숨김 뜻", false, false, "숨김밈"),
                        org.assertj.core.groups.Tuple.tuple("경고 뜻", false, true, "경고밈"));
        assertThat(opinions.content()).extracting(AdminMemberActivitiesResponse::title).doesNotContain("지운 뜻");
        assertThat(opinions.content()).allSatisfy(row -> {
            assertThat(row.kind()).isEqualTo("meme-opinion");
            assertThat(row.content()).isNotBlank();
        });

        PageResponse<AdminMemberActivitiesResponse> comments = adminMemberService.getActivities(writer, "meme-comment", 0, 10);
        assertThat(comments.content()).extracting(AdminMemberActivitiesResponse::content, AdminMemberActivitiesResponse::title,
                        AdminMemberActivitiesResponse::hidden, AdminMemberActivitiesResponse::openable, AdminMemberActivitiesResponse::targetName)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("댓글", null, false, true, "공개밈"),
                        org.assertj.core.groups.Tuple.tuple("대댓글", null, false, true, "공개밈"),
                        org.assertj.core.groups.Tuple.tuple("숨긴의견 댓글", null, false, false, "공개밈"),
                        org.assertj.core.groups.Tuple.tuple("숨김문서 댓글", null, false, false, "숨김밈"));

        assertThat(adminMemberService.getActivities(writer, "item-question", 0, 10).content())
                .extracting(AdminMemberActivitiesResponse::title, AdminMemberActivitiesResponse::hidden, AdminMemberActivitiesResponse::openable,
                        AdminMemberActivitiesResponse::targetId)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("공개 질문", false, true, openQuestion),
                        org.assertj.core.groups.Tuple.tuple("숨긴 질문", true, false, hiddenQuestion));

        assertThat(adminMemberService.getActivities(writer, "item-recommendation", 0, 10).content())
                .extracting(AdminMemberActivitiesResponse::title, AdminMemberActivitiesResponse::content, AdminMemberActivitiesResponse::hidden,
                        AdminMemberActivitiesResponse::openable, AdminMemberActivitiesResponse::targetName)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("공개 양말", "공개 설명", false, true, "공개 질문"),
                        org.assertj.core.groups.Tuple.tuple("숨긴 양말", "숨긴 설명", true, false, "공개 질문"),
                        org.assertj.core.groups.Tuple.tuple("숨긴질문의 양말", "질문숨김 설명", false, false, "숨긴 질문"));

        assertThat(adminMemberService.getActivities(writer, "item-comment", 0, 10).content())
                .extracting(AdminMemberActivitiesResponse::content, AdminMemberActivitiesResponse::openable, AdminMemberActivitiesResponse::targetName)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("아이템 댓글", true, "공개 질문"),
                        org.assertj.core.groups.Tuple.tuple("아이템 대댓글", true, "공개 질문"),
                        org.assertj.core.groups.Tuple.tuple("부모 댓글", true, "공개 질문"),
                        org.assertj.core.groups.Tuple.tuple("숨긴질문 댓글", false, "숨긴 질문"));

        assertThat(adminMemberService.getActivities(writer, "rating-review", 0, 10).content())
                .extracting(AdminMemberActivitiesResponse::id, AdminMemberActivitiesResponse::title, AdminMemberActivitiesResponse::hidden,
                        AdminMemberActivitiesResponse::openable, AdminMemberActivitiesResponse::targetName, AdminMemberActivitiesResponse::sentiment)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(openReview, "공개 후기", false, true, "공개 콘텐츠", "like"),
                        org.assertj.core.groups.Tuple.tuple(hiddenContentReview, "콘텐츠숨김 후기", false, false, "숨긴 콘텐츠",
                                "dislike"),
                        org.assertj.core.groups.Tuple.tuple(writerHiddenReview, "숨긴 후기", true, false, "후기숨김 콘텐츠", "like"));
        // 평점 후기가 아닌 종류는 sentiment가 없다
        assertThat(adminMemberService.getActivities(writer, "item-comment", 0, 10).content())
                .extracting(AdminMemberActivitiesResponse::sentiment).containsOnlyNulls();
    }

    @Test
    @DisplayName("최근 순이고 같은 시각이면 id 내림차순이다. 페이지를 넘겨도 빠지거나 겹치지 않는다")
    void 순서와_페이지() {
        Long other = register("page-other@test.com");
        Long writer = register("page-writer@test.com");
        Meme meme = memeRepository.save(Meme.create("페이지밈", other, "https://youtu.be/page249", null));
        for (int i = 0; i < 12; i++) {
            interpretationRepository.save(MemeInterpretation.create(meme.getId(), writer, "뜻" + i, "본문" + i));
        }
        entityManager.flush();
        entityManager.createNativeQuery(
                        "update meme_interpretations set created_at = timestamp '2026-01-01 00:00:00' where user_id = :userId")
                .setParameter("userId", writer)
                .executeUpdate();
        entityManager.clear();

        List<Long> ids = new ArrayList<>();
        int page = 0;
        PageResponse<AdminMemberActivitiesResponse> current;
        do {
            current = adminMemberService.getActivities(writer, "meme-opinion", page, 5);
            assertThat(current.totalElements()).isEqualTo(12);
            ids.addAll(current.content().stream().map(AdminMemberActivitiesResponse::id).toList());
            page++;
        } while (current.hasNext());

        assertThat(page).isEqualTo(3);
        assertThat(ids).doesNotHaveDuplicates().hasSize(12).isSortedAccordingTo(Comparator.reverseOrder());
    }

    @Test
    @DisplayName("한 페이지의 대상 이름은 줄 수만큼 조회가 늘지 않는다")
    void 조회_수() {
        Long other = register("stat-other@test.com");
        Long writer = register("stat-writer@test.com");
        List<Long> opinionIds = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Meme meme = memeRepository.save(Meme.create("통계밈" + i, other, "https://youtu.be/stat249" + i, null));
            opinionIds.add(interpretationRepository.save(
                    MemeInterpretation.create(meme.getId(), writer, "뜻" + i, "본문" + i)).getId());
        }
        for (Long opinionId : opinionIds) {
            memeCommentRepository.save(MemeComment.create(opinionId, null, writer, "댓글" + opinionId));
        }
        entityManager.flush();
        entityManager.clear();

        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertThat(memeAdminService.getMemberOpinions(writer, 0, 10).content()).hasSize(4);
            long opinionQueries = statistics.getPrepareStatementCount();
            statistics.clear();
            assertThat(memeAdminService.getMemberComments(writer, 0, 10).content()).hasSize(4);
            long commentQueries = statistics.getPrepareStatementCount();
            // 목록·개수·대상 묶음. 줄마다 대상을 읽으면 4를 넘긴다
            assertThat(opinionQueries).isLessThanOrEqualTo(4);
            assertThat(commentQueries).isLessThanOrEqualTo(5);
        } finally {
            statistics.clear();
            statistics.setStatisticsEnabled(enabled);
        }
    }

    @Test
    @DisplayName("없는 회원은 404, 없는 종류는 400")
    void 없는_회원과_종류() {
        Long writer = register("missing-act@test.com");
        assertThatThrownBy(() -> adminMemberService.getActivityCounts(writer + 1000))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
        assertThatThrownBy(() -> adminMemberService.getActivities(writer + 1000, "meme-opinion", 0, 10))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
        assertThatThrownBy(() -> adminMemberService.getActivities(writer, "meme", 0, 10))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(AdminErrorCode.ADMIN_INVALID_ACTIVITY_KIND);
    }
}
