package com.trendizm.backend.save.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.save.application.dto.SavesMeResponse;
import com.trendizm.backend.save.application.dto.command.SavedContentQuery;
import com.trendizm.backend.save.application.exception.SaveErrorCode;
import com.trendizm.backend.save.application.port.SaveService;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SaveServiceTest {

    @Autowired private SaveService saveService;
    @Autowired private MemberService memberService;
    @Autowired private ItemService itemService;
    @Autowired private RatingService ratingService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long saver;
    private Long other;
    private Long questionId;
    private Long contentId;
    private Meme meme;

    /** 질문 글·평점 콘텐츠·밈 문서가 하나씩 공개되어 있다 */
    @BeforeEach
    void setUp() {
        saver = memberService.register(new RegisterMemberCommand("saver@test.com", "encoded", "저장한사람", false));
        other = memberService.register(new RegisterMemberCommand("other@test.com", "encoded", "다른사람", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(other, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "여름의 끝에서", null, null, null, null, null)).id();
        meme = memeRepository.save(Meme.create("TMI", other, "https://youtu.be/tmi01", "TMI 뜻"));
    }

    private PageResponse<SavesMeResponse> mySaves(Long userId, SaveTargetContent type) {
        return saveService.getMySaves(new SavedContentQuery(userId, type, 0, 10));
    }

    private long rowsOf(Long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM saves WHERE user_id = ?", Long.class, userId);
    }

    @Test
    @DisplayName("저장하면 저장 여부가 true가 되고, 해제하면 false가 된다. 다른 회원에게는 false다")
    void 저장과_해제() {
        assertThat(saveService.saveItem(saver, questionId).saved()).isTrue();

        assertThat(saveService.getItemStatus(saver, questionId).saved()).isTrue();
        assertThat(saveService.getItemStatus(other, questionId).saved()).isFalse();

        assertThat(saveService.unsaveItem(saver, questionId).saved()).isFalse();
        assertThat(saveService.getItemStatus(saver, questionId).saved()).isFalse();
    }

    @Test
    @DisplayName("로그인하지 않았으면 저장 여부는 false다")
    void 비로그인_저장_여부() {
        saveService.saveItem(saver, questionId);

        assertThat(saveService.getItemStatus(null, questionId).saved()).isFalse();
    }

    @Test
    @DisplayName("같은 글을 두 번 저장해도 한 줄만 남고, 저장하지 않은 글을 해제해도 오류가 나지 않는다")
    void 중복_저장과_없는_해제() {
        saveService.saveItem(saver, questionId);
        saveService.saveItem(saver, questionId);

        assertThat(rowsOf(saver)).isEqualTo(1);
        assertThat(saveService.unsaveRating(saver, contentId).saved()).isFalse();
    }

    @Test
    @DisplayName("없거나 숨긴 글은 저장할 수 없다")
    void 숨긴_글은_저장할_수_없다() {
        itemService.changeQuestionVisibility(questionId, false);
        ratingService.changeContentVisibility(contentId, false);
        meme.hide();

        List<ThrowingCallable> saves = List.of(() -> saveService.saveItem(saver, questionId),
                () -> saveService.saveRating(saver, contentId), () -> saveService.saveMeme(saver, meme.getId()),
                () -> saveService.saveItem(saver, -1L));
        for (ThrowingCallable save : saves) {
            assertThatThrownBy(save).isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(SaveErrorCode.SAVE_TARGET_NOT_FOUND);
        }
        assertThat(rowsOf(saver)).isZero();
    }

    @Test
    @DisplayName("내 저장 목록은 최근 저장한 순이고, 종류마다 그 콘텐츠 정보를 담는다")
    void 내_저장_목록() {
        saveService.saveItem(saver, questionId);
        saveService.saveRating(saver, contentId);
        saveService.saveMeme(saver, meme.getId());
        saveService.saveRating(other, contentId);

        PageResponse<SavesMeResponse> page = mySaves(saver, null);

        assertThat(page.content())
                .extracting(SavesMeResponse::type, SavesMeResponse::targetId, SavesMeResponse::available)
                .containsExactly(
                        tuple("meme", meme.getId(), true),
                        tuple("rating", contentId, true),
                        tuple("item", questionId, true));
        SavesMeResponse savedMeme = page.content().get(0);
        SavesMeResponse savedRating = page.content().get(1);
        SavesMeResponse savedItem = page.content().get(2);
        assertThat(savedMeme.meme().word()).isEqualTo("tmi");
        assertThat(savedRating.rating().title()).isEqualTo("여름의 끝에서");
        assertThat(savedItem.item().title()).isEqualTo("양말 추천해주세요");
        assertThat(savedItem.rating()).isNull();
        assertThat(savedItem.meme()).isNull();
    }

    @Test
    @DisplayName("종류로 거를 수 있다")
    void 종류로_거르기() {
        saveService.saveItem(saver, questionId);
        saveService.saveRating(saver, contentId);

        assertThat(mySaves(saver, SaveTargetContent.RATING_CONTENT).content())
                .extracting(SavesMeResponse::type)
                .containsExactly("rating");
    }

    @Test
    @DisplayName("저장한 뒤 숨겨진 글은 목록에 남지만 볼 수 없는 글(available = false)로 오고, 해제할 수 있다")
    void 저장한_뒤_숨겨진_글() {
        saveService.saveItem(saver, questionId);
        saveService.saveRating(saver, contentId);
        saveService.saveMeme(saver, meme.getId());
        itemService.changeQuestionVisibility(questionId, false);
        ratingService.changeContentVisibility(contentId, false);
        meme.hide();

        assertThat(mySaves(saver, null).content())
                .extracting(SavesMeResponse::available, SavesMeResponse::item,
                        SavesMeResponse::rating, SavesMeResponse::meme)
                .containsOnly(tuple(false, null, null, null));

        saveService.unsaveItem(saver, questionId);
        assertThat(mySaves(saver, null).content()).hasSize(2);
    }

    @Test
    @DisplayName("내가 저장한 수는 숨겨진 대상까지 세고, 다른 회원의 저장은 세지 않는다")
    void 저장한_수() {
        saveService.saveItem(saver, questionId);
        saveService.saveRating(saver, contentId);
        saveService.saveItem(other, questionId);
        itemService.changeQuestionVisibility(questionId, false);

        assertThat(saveService.countMine(saver).count()).isEqualTo(2);
        assertThat(saveService.countMine(other).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("탈퇴 회원이 익명화되면 그 회원의 저장 기록만 지운다")
    void 익명화되면_저장_기록을_지운다() {
        saveService.saveItem(saver, questionId);
        saveService.saveMeme(saver, meme.getId());
        saveService.saveItem(other, questionId);

        eventPublisher.publishEvent(new MemberAnonymizedEvent(saver));

        assertThat(rowsOf(saver)).isZero();
        assertThat(rowsOf(other)).isEqualTo(1);
    }
}
