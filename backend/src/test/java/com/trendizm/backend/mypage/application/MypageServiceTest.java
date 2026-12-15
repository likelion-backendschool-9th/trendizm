package com.trendizm.backend.mypage.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.mypage.application.dto.MypageResponse;
import com.trendizm.backend.mypage.application.port.MypageService;
import com.trendizm.backend.point.application.port.PointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 마이페이지 활동 요약(#189). 포인트·밈·아이템 서비스로 실제 데이터를 만들어 센다 */
@SpringBootTest
@Transactional
class MypageServiceTest {

    private static final String SOURCE = "https://youtube.com/watch?v=mypage01";

    @Autowired private MypageService mypageService;
    @Autowired private MemberService memberService;
    @Autowired private PointService pointService;
    @Autowired private ItemService itemService;
    @Autowired private MemeInterpretationService interpretationService;
    @Autowired private MemeCommentService memeCommentService;

    private Long me;
    private Long other;

    @BeforeEach
    void setUp() {
        me = memberService.register(new RegisterMemberCommand("me@test.com", "encoded", "나", false));
        other = memberService.register(new RegisterMemberCommand("other@test.com", "encoded", "다른회원", false));
    }

    @Test
    @DisplayName("포인트를 받은 적 없고 댓글도 없으면 0, 0")
    void 처음() {
        assertThat(mypageService.getSummary(me)).isEqualTo(new MypageResponse(0, 0));
    }

    @Test
    @DisplayName("보유 포인트는 지갑 잔액, 댓글 수는 밈 댓글 + 아이템 댓글(대댓글 포함). 삭제한 댓글과 다른 회원의 댓글은 세지 않는다")
    void 요약() {
        pointService.rewardForReview(me, 1L, 300);

        Long questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(other, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        Long itemComment = itemService.createComment(new CreateItemCommentCommand(questionId, null, me, "댓글")).id();
        itemService.createComment(new CreateItemCommentCommand(questionId, itemComment, me, "대댓글"));
        Long deleted = itemService.createComment(new CreateItemCommentCommand(questionId, null, me, "지울 댓글")).id();
        itemService.deleteComment(deleted, me);
        itemService.createComment(new CreateItemCommentCommand(questionId, null, other, "남의 댓글"));

        Long opinion = interpretationService.createInterpretation(
                new CreateMemeInterpretationCommand("마이페이지밈", other, "뜻", "내용", SOURCE, "제목")).id();
        memeCommentService.createComment(new CreateMemeCommentCommand(opinion, null, me, "밈 댓글"));

        assertThat(mypageService.getSummary(me)).isEqualTo(new MypageResponse(300, 3));
        assertThat(mypageService.getSummary(other).commentCount()).isEqualTo(1);
    }
}
