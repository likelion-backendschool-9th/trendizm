package com.trendizm.backend.rating.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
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

@WebMvcTest(RatingAccuseController.class)
@Import(SecurityConfig.class)
class RatingAccuseControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());
    private static final String ACCUSE = "/api/ratings/reviews/{reviewId}/accuses";
    private static final RatingsReviewAccusesResponse ACCUSED =
            new RatingsReviewAccusesResponse(1L, "hate", "비하 표현", LocalDateTime.now());

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RatingAccuseService ratingAccuseService;

    private static MockHttpServletRequestBuilder accuse(Object reviewId, String body) {
        return post(ACCUSE, reviewId).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("로그인하면 후기를 신고할 수 있다 (201). 내용은 앞뒤 공백을 지우고, 보이지 않는 글자만 있으면 null로 넘긴다")
    void 신고() throws Exception {
        given(ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(3L, 7L, "hate", "비하 표현")))
                .willReturn(ACCUSED);
        given(ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(4L, 7L, "ad", null))).willReturn(ACCUSED);

        mockMvc.perform(accuse(3L, "{\"reason\":\"hate\",\"description\":\"  비하 표현 \"}").with(user(LOGIN_USER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.reason").value("hate"))
                .andExpect(jsonPath("$.target").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist());
        mockMvc.perform(accuse(4L, "{\"reason\":\"ad\",\"description\":\"\\u200B \"}").with(user(LOGIN_USER)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("로그인하지 않으면 401이고 서비스를 부르지 않는다")
    void 비로그인_신고() throws Exception {
        mockMvc.perform(accuse(3L, "{\"reason\":\"hate\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ratingAccuseService);
    }

    @Test
    @DisplayName("사유가 비었거나, 내용에 제어 문자가 있거나 500자를 넘으면 400 INVALID_INPUT")
    void 잘못된_요청() throws Exception {
        for (String body : new String[] {
                "{}",
                "{\"reason\":\" \"}",
                "{\"reason\":\"etc\",\"description\":\"광고\\u0000\"}",
                "{\"reason\":\"etc\",\"description\":\"" + "가".repeat(501) + "\"}"}) {
            mockMvc.perform(accuse(3L, body).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(ratingAccuseService);
    }

    @Test
    @DisplayName("서비스의 실패는 에러 코드대로 나간다: 없는 후기 404, 자기 후기 400, 중복 409")
    void 서비스_실패() throws Exception {
        given(ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(99L, 7L, "hate", null)))
                .willThrow(new BusinessException(RatingErrorCode.RATING_REVIEW_NOT_FOUND));
        given(ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(4L, 7L, "hate", null)))
                .willThrow(new BusinessException(AccuseErrorCode.ACCUSE_OWN_TARGET));
        given(ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(3L, 7L, "hate", null)))
                .willThrow(new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS));

        mockMvc.perform(accuse(99L, "{\"reason\":\"hate\"}").with(user(LOGIN_USER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RATING_REVIEW_NOT_FOUND"));
        mockMvc.perform(accuse(4L, "{\"reason\":\"hate\"}").with(user(LOGIN_USER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACCUSE_OWN_TARGET"));
        mockMvc.perform(accuse(3L, "{\"reason\":\"hate\"}").with(user(LOGIN_USER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCUSE_ALREADY_EXISTS"));
    }
}
