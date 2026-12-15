package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.admin.application.dto.AdminMembersResponse;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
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
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 회원 목록에 여러 도메인의 활동 수를 붙이는지. 검색·상태·이용 제한은 MemberAdminServiceTest에서 본다 */
@SpringBootTest
@Transactional
class AdminMemberServiceTest {

    @Autowired private AdminMemberService adminMemberService;
    @Autowired private MemberService memberService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;
    @Autowired private MemeCommentRepository memeCommentRepository;
    @Autowired private ItemService itemService;
    @Autowired private RatingService ratingService;

    private Long register(String email, String nickname) {
        return memberService.register(new RegisterMemberCommand(email, "encoded", nickname, false));
    }

    @Test
    @DisplayName("활동 수: 글은 밈 의견·질문 글·추천 아이템, 댓글은 밈·아이템, 평점은 후기. 숨긴 글은 세고 삭제한 댓글은 세지 않는다")
    void 활동_수() {
        Long quiet = register("quiet@test.com", "조용한사람");
        Long other = register("other@test.com", "다른사람");
        Long writer = register("writer@test.com", "글쓴이");
        Meme meme = memeRepository.save(Meme.create("TMI", other, "https://youtu.be/tmi01", null));
        MemeInterpretation opinion = interpretationRepository.save(MemeInterpretation.create(meme.getId(), writer, "뜻", "설명"));
        interpretationRepository.save(MemeInterpretation.create(meme.getId(), writer, "숨긴 뜻", "설명")).hide();
        MemeComment comment = memeCommentRepository.save(MemeComment.create(opinion.getId(), null, writer, "댓글"));
        memeCommentRepository.save(MemeComment.create(opinion.getId(), comment.getId(), writer, "대댓글"));
        memeCommentRepository.save(MemeComment.create(opinion.getId(), null, writer, "지운 댓글")).markDeleted();
        Long question = itemService.createQuestion(
                new CreateItemQuestionCommand(writer, ItemSubcategory.CLOTHING, "양말 추천해주세요", "본문")).id();
        itemService.createRecommendation(new CreateItemCommand(question, writer, "울 양말", null, null, List.of(), "설명",
                null, null, List.of(ItemAdDisclosure.NONE)));
        itemService.createComment(new CreateItemCommentCommand(question, null, writer, "댓글"));
        Long deleted = itemService.createComment(new CreateItemCommentCommand(question, null, writer, "지울 댓글")).id();
        itemService.deleteComment(deleted, writer);
        itemService.createComment(new CreateItemCommentCommand(question, null, other, "남의 댓글"));
        Long content = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "여름의 끝에서", null, null, null, null, null)).id();
        ratingService.saveReview(new SaveRatingReviewCommand(content, writer, Sentiment.LIKE, 5, "제목", "본문", null, null));

        List<AdminMembersResponse> members = adminMemberService.getMembers("all", "@test.com", 0, 20).content();

        assertThat(members).extracting(AdminMembersResponse::id).containsExactly(writer, other, quiet);
        assertThat(members.get(0)).extracting(AdminMembersResponse::postCount, AdminMembersResponse::commentCount,
                AdminMembersResponse::reviewCount).containsExactly(4L, 3L, 1L);
        assertThat(members.get(1)).extracting(AdminMembersResponse::postCount, AdminMembersResponse::commentCount,
                AdminMembersResponse::reviewCount).containsExactly(0L, 1L, 0L);
        assertThat(members.get(2)).extracting(AdminMembersResponse::postCount, AdminMembersResponse::commentCount,
                AdminMembersResponse::reviewCount).containsExactly(0L, 0L, 0L);
    }

    @Test
    @DisplayName("조건에 맞는 회원이 없으면 빈 목록")
    void 빈_목록() {
        assertThat(adminMemberService.getMembers("all", "없는사람", 0, 20).content()).isEmpty();
    }
}
