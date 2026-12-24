package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.WebPageTitleClient;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/** fetch-enabled=false면 문서가 만들어져도 게시판을 채우지 않는다. 기본 테스트 설정이 false다 */
@SpringBootTest
@Sql(statements = {"DELETE FROM meme_interpretations", "DELETE FROM memes", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemeSourceSubforumDisabledTest {

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemberService memberService;

    @MockitoBean
    private WebPageTitleClient webPageTitleClient;

    @Test
    @DisplayName("fetch-enabled=false면 문서가 만들어져도 게시판 페이지에 접속하지 않는다")
    void 채우지_않음() throws Exception {
        Long writer = memberService.register(new RegisterMemberCommand("nosub@test.com", "encoded", "끈사람", false));

        Long memeId = interpretationService.createInterpretation(new CreateMemeInterpretationCommand(
                "TMI", writer, "뜻", "내용",
                "https://gall.dcinside.com/board/view?id=dcbest&no=118482", null)).memeId();

        Thread.sleep(300);
        verify(webPageTitleClient, never()).fetchTitle(any());
        assertThat(memeRepository.findById(memeId).orElseThrow().getSourceSubforumName()).isNull();
    }
}
