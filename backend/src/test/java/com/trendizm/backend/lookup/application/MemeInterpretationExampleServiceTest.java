package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.global.error.ErrorResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeInterpretationsResponse;
import com.trendizm.backend.lookup.application.dto.command.AddMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationSort;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 의견 예문: 개수·길이·줄바꿈·제어 문자, 빈 값 버리기, 수정에서 빈 배열로 지우기 */
@SpringBootTest
@Transactional
class MemeInterpretationExampleServiceTest {

    private static final String SOURCE = "https://example.com/examples";

    @Autowired
    private MemeInterpretationService interpretationService;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private MemberService memberService;

    private Long writer;

    @BeforeEach
    void setUp() {
        writer = memberService.register(new RegisterMemberCommand("examples@test.com", "encoded", "예문작성", false));
    }

    private CreateMemeInterpretationCommand create(String word, List<String> examples) {
        return new CreateMemeInterpretationCommand(word, writer, "뜻", "내용", SOURCE + "/" + word, "제목", examples);
    }

    @Test
    @DisplayName("예문 0개와 보이는 글자가 없는 예문(공백·한글 채움·폭 없는 공백·NBSP·점자 빈칸)만 보내면 저장하지 않고 응답은 빈 배열이다")
    void 예문_없음() {
        LookupInterpretationsResponse omitted = interpretationService.createInterpretation(create("없는예문", null));
        LookupInterpretationsResponse empty = interpretationService.createInterpretation(create("빈배열", List.of()));
        LookupInterpretationsResponse blanks = interpretationService.createInterpretation(
                create("공백예문", List.of("", "  ", "\n", "\t", "\u3164", "\u200B", "\u00A0", "\u2800")));

        for (LookupInterpretationsResponse created : List.of(omitted, empty, blanks)) {
            assertThat(created.examples()).isEmpty();
            assertThat(interpretationRepository.findById(created.id()).orElseThrow().getExamples()).isNull();
        }
    }

    @Test
    @DisplayName("예문 3개는 앞뒤 공백을 지운 뒤 줄바꿈으로 저장하고, 목록·단건 응답에 담는다")
    void 예문_3개() {
        LookupInterpretationsResponse created = interpretationService.createInterpretation(
                create("세개", List.of("  하나  ", "둘", "셋")));
        LookupMemeInterpretationsResponse added = interpretationService.addInterpretation(
                new AddMemeInterpretationCommand(created.memeId(), writer, "추가 뜻", "추가 내용",
                        List.of(" 넷 ", "다섯", "여섯")));

        assertThat(created.examples()).containsExactly("하나", "둘", "셋");
        assertThat(interpretationRepository.findById(created.id()).orElseThrow().getExamples()).isEqualTo("하나\n둘\n셋");
        assertThat(added.examples()).containsExactly("넷", "다섯", "여섯");
        assertThat(interpretationService.getInterpretation(created.id(), null).examples()).containsExactly("하나", "둘", "셋");
        assertThat(interpretationService.getInterpretations(created.memeId(), null, MemeInterpretationSort.LATEST, 0, 20)
                .content()).extracting(LookupMemeInterpretationsResponse::examples)
                .containsExactly(List.of("넷", "다섯", "여섯"), List.of("하나", "둘", "셋"));
    }

    @Test
    @DisplayName("예문 4개는 INVALID_INPUT")
    void 예문_4개() {
        assertExamplesRejected(create("네개", List.of("하나", "둘", "셋", "넷")), "3개까지");
    }

    @Test
    @DisplayName("예문 50자는 저장하고 51자는 INVALID_INPUT")
    void 예문_길이() {
        String fifty = "가".repeat(50);
        LookupInterpretationsResponse created = interpretationService.createInterpretation(create("쉰자", List.of(fifty)));

        assertThat(created.examples()).containsExactly(fifty);
        assertThat(interpretationRepository.findById(created.id()).orElseThrow().getExamples()).isEqualTo(fifty);
        assertExamplesRejected(create("긴예문", List.of("가".repeat(51))), "50자");
    }

    @Test
    @DisplayName("예문 안 줄바꿈과 제어 문자는 INVALID_INPUT")
    void 예문_줄바꿈과_제어_문자() {
        assertExamplesRejected(create("줄바꿈", List.of("첫 줄\n둘째 줄")), "줄바꿈");
        assertExamplesRejected(create("캐리지", List.of("첫 줄\r\n둘째 줄")), "줄바꿈");
        assertExamplesRejected(create("널문자", List.of("예\u0000문")), "쓸 수 없는 문자");
        assertExamplesRejected(create("벨문자", List.of("\u0007경고")), "쓸 수 없는 문자");
    }

    @Test
    @DisplayName("수정에서 빈 배열을 보내면 예문을 모두 지운다")
    void 수정에서_예문_지우기() {
        LookupInterpretationsResponse created = interpretationService.createInterpretation(
                create("고칠예문", List.of("하나", "둘")));

        LookupInterpretationResponse cleared = interpretationService.updateInterpretation(
                new UpdateMemeInterpretationCommand(created.id(), writer, "고친 뜻", "고친 내용", List.of()));

        assertThat(cleared.examples()).isEmpty();
        assertThat(cleared.meaning()).isEqualTo("고친 뜻");
        MemeInterpretation saved = interpretationRepository.findById(created.id()).orElseThrow();
        assertThat(saved.getExamples()).isNull();
        assertThat(saved.getContent()).isEqualTo("고친 내용");

        LookupInterpretationResponse replaced = interpretationService.updateInterpretation(
                new UpdateMemeInterpretationCommand(created.id(), writer, "고친 뜻", "고친 내용", List.of(" 새 예문 ")));
        assertThat(replaced.examples()).containsExactly("새 예문");
        assertThat(saved.getExamples()).isEqualTo("새 예문");
    }

    private void assertExamplesRejected(CreateMemeInterpretationCommand command, String messagePart) {
        assertThatThrownBy(() -> interpretationService.createInterpretation(command))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> {
                    BusinessException business = (BusinessException) error;
                    assertThat(business.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
                    assertThat(business.getErrors()).extracting(ErrorResponse.FieldError::field).containsExactly("examples");
                    assertThat(business.getErrors()).extracting(ErrorResponse.FieldError::message)
                            .allMatch(message -> message.contains(messagePart));
                });
    }

    @Test
    @DisplayName("신고에 쓰는 글(getText)은 예문이 있으면 끝에 예문 줄을 붙이고, 없으면 예전과 같다")
    void 신고_글에_예문() {
        MemeInterpretation withExamples = MemeInterpretation.create(1L, writer, "뜻", "내용", List.of("하나", "둘"));
        MemeInterpretation without = MemeInterpretation.create(1L, writer, "뜻", "내용");

        assertThat(withExamples.getText()).isEqualTo("뜻\n\n내용\n\n예문:\n- 하나\n- 둘");
        assertThat(without.getText()).isEqualTo("뜻\n\n내용");
    }
}
