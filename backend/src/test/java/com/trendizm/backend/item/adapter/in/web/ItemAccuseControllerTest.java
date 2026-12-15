package com.trendizm.backend.item.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.accuse.application.dto.ItemAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsRecommendationAccusesResponse;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(ItemAccuseController.class)
@Import(SecurityConfig.class)
class ItemAccuseControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());
    private static final String QUESTION = "/api/items/{itemId}/accuses";
    private static final String RECOMMENDATION = "/api/items/recommendations/{id}/accuses";
    private static final String COMMENT = "/api/items/comments/{id}/accuses";
    private static final LocalDateTime ACCUSED_AT = LocalDateTime.now();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ItemAccuseService itemAccuseService;

    private static MockHttpServletRequestBuilder accuse(String path, Object id, String body) {
        return post(path, id).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("로그인하면 질문 글·추천 아이템·댓글을 같은 요청 형식으로 신고한다 (201). 내용은 앞뒤 공백을 지워 넘긴다")
    void 신고() throws Exception {
        CreateItemAccuseCommand question = new CreateItemAccuseCommand(3L, 7L, "false_info", "가격이 다릅니다");
        given(itemAccuseService.accuseQuestion(question))
                .willReturn(new ItemAccusesResponse(1L, "false_info", "가격이 다릅니다", ACCUSED_AT));
        given(itemAccuseService.accuseRecommendation(new CreateItemAccuseCommand(5L, 7L, "ad", null)))
                .willReturn(new ItemsRecommendationAccusesResponse(1L, "false_info", "가격이 다릅니다", ACCUSED_AT));
        given(itemAccuseService.accuseComment(new CreateItemAccuseCommand(9L, 7L, "etc", "도배")))
                .willReturn(new ItemsCommentAccusesResponse(1L, "false_info", "가격이 다릅니다", ACCUSED_AT));

        mockMvc.perform(accuse(QUESTION, 3L, "{\"reason\":\"false_info\",\"description\":\"  가격이 다릅니다 \"}")
                        .with(user(LOGIN_USER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.reason").value("false_info"))
                .andExpect(jsonPath("$.target").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist());
        mockMvc.perform(accuse(RECOMMENDATION, 5L, "{\"reason\":\"ad\",\"description\":\"\\u200B \"}").with(user(LOGIN_USER)))
                .andExpect(status().isCreated());
        mockMvc.perform(accuse(COMMENT, 9L, "{\"reason\":\"etc\",\"description\":\" 도배 \"}").with(user(LOGIN_USER)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("로그인하지 않으면 셋 다 401이고 서비스를 부르지 않는다")
    void 비로그인_신고() throws Exception {
        for (String path : new String[] {QUESTION, RECOMMENDATION, COMMENT}) {
            mockMvc.perform(accuse(path, 3L, "{\"reason\":\"hate\"}"))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(itemAccuseService);
    }

    @Test
    @DisplayName("사유가 비었거나, 내용에 제어 문자가 있거나 500자를 넘으면 400 INVALID_INPUT")
    void 잘못된_요청() throws Exception {
        for (String body : new String[] {
                "{}",
                "{\"reason\":\" \"}",
                "{\"reason\":\"etc\",\"description\":\"광고\\u0000\"}",
                "{\"reason\":\"etc\",\"description\":\"" + "가".repeat(501) + "\"}"}) {
            mockMvc.perform(accuse(QUESTION, 3L, body).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(itemAccuseService);
    }

    @Test
    @DisplayName("서비스의 실패는 에러 코드대로 나간다: 잠긴 아이템 403, 없는 댓글 404, 중복 409")
    void 서비스_실패() throws Exception {
        given(itemAccuseService.accuseRecommendation(new CreateItemAccuseCommand(5L, 7L, "ad", null)))
                .willThrow(new BusinessException(ItemErrorCode.ITEM_ACCUSE_NOT_UNLOCKED));
        given(itemAccuseService.accuseComment(new CreateItemAccuseCommand(99L, 7L, "ad", null)))
                .willThrow(new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
        given(itemAccuseService.accuseQuestion(new CreateItemAccuseCommand(3L, 7L, "ad", null)))
                .willThrow(new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS));

        mockMvc.perform(accuse(RECOMMENDATION, 5L, "{\"reason\":\"ad\"}").with(user(LOGIN_USER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ITEM_ACCUSE_NOT_UNLOCKED"));
        mockMvc.perform(accuse(COMMENT, 99L, "{\"reason\":\"ad\"}").with(user(LOGIN_USER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ITEM_COMMENT_NOT_FOUND"));
        mockMvc.perform(accuse(QUESTION, 3L, "{\"reason\":\"ad\"}").with(user(LOGIN_USER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCUSE_ALREADY_EXISTS"));
    }
}
