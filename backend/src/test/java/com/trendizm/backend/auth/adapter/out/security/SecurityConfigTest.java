package com.trendizm.backend.auth.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.admin.application.port.AdminAccuseService;
import com.trendizm.backend.admin.application.port.AdminFeedService;
import com.trendizm.backend.admin.application.port.AdminItemService;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.admin.application.port.AdminRatingService;
import com.trendizm.backend.auth.application.port.AuthService;
import com.trendizm.backend.auth.application.port.EmailVerificationService;
import com.trendizm.backend.auth.application.port.PasswordResetService;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.FeedCollectService;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.port.MemeAccuseService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeCreateService;
import com.trendizm.backend.lookup.application.port.MemeInterpretationService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeThumbnailService;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.mypage.application.port.MypageService;
import com.trendizm.backend.notification.application.port.NotificationService;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.ranking.application.port.RankingEditService;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.RankingThumbnailService;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.save.application.port.SaveService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 루트 AGENTS.md "로그인 없이 허용할 경로는 SecurityConfig의 permitAll 목록에 추가한다"를 검사한다.
 * 새 컨트롤러를 만들면 ACCESS에 공개 여부를 추가해야 테스트가 통과한다.
 * ACCESS의 true는 "조회(GET)만 공개"라는 뜻이다. 쓰기 요청은 /api/auth를 빼고 모두 로그인을 요구한다.
 */
@WebMvcTest
@Import(SecurityConfig.class)
@DisplayName("SecurityConfig 공개 경로 규칙")
class SecurityConfigTest {

    /** 컨트롤러 @RequestMapping 경로 → 로그인 없이 허용하면 true */
    private static final Map<String, Boolean> ACCESS = Map.ofEntries(
            Map.entry("/api/auth", true),
            Map.entry("/api/activity/popular-searches", true),
            Map.entry("/api/activity/me", false),
            // 피드는 목록(GET /api/feeds), 플랫폼 목록(GET /api/feeds/categories), 키워드 목록(GET /api/feeds/clusters/preview)만
            // 공개하고 나머지 아래 경로는 로그인이 필요하다. 세 경로의 공개는 피드_목록_플랫폼_키워드만_로그인_없이_본다에서 검사한다
            Map.entry("/api/feeds", false),
            Map.entry("/api/feeds/clusters", false),
            Map.entry("/api/items", true),
            Map.entry("/api/lookup/comments", true),
            Map.entry("/api/lookup/interpretations", true),
            Map.entry("/api/lookup/memes", true),
            Map.entry("/api/rankings", true),
            Map.entry("/api/ratings", true),
            Map.entry("/api/chat", false),
            Map.entry("/api/notifications", false),
            Map.entry("/api/points", false),
            Map.entry("/api/members/me", false),
            Map.entry("/api/mypage", false),
            Map.entry("/api/saves", false),
            Map.entry("/api/admin/accuses", false),
            Map.entry("/api/admin/feeds", false),
            Map.entry("/api/admin/items", false),
            Map.entry("/api/admin/lookup", false),
            Map.entry("/api/admin/members", false),
            Map.entry("/api/admin/points", false),
            Map.entry("/api/admin/memes", false),
            Map.entry("/api/admin/moderation", false),
            Map.entry("/api/admin/ratings", false),
            Map.entry("/api/admin/rankings", false));

    /** 가입·로그인·재발급·로그아웃은 로그인 전에 POST로 부르므로 쓰기 검사에서 뺀다 */
    private static final String AUTH = "/api/auth";

    private static final List<HttpMethod> WRITE_METHODS =
            List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RequestMappingHandlerMapping handlerMapping;

    @MockitoBean private AdminAccuseService adminAccuseService;
    @MockitoBean private AdminFeedService adminFeedService;
    @MockitoBean private AdminItemService adminItemService;
    @MockitoBean private AdminMemberService adminMemberService;
    @MockitoBean private AdminMemeService adminMemeService;
    @MockitoBean private AdminModerationService adminModerationService;
    @MockitoBean private AdminPointService adminPointService;
    @MockitoBean private AdminRatingService adminRatingService;
    @MockitoBean private AuthService authService;
    @MockitoBean private EmailVerificationService emailVerificationService;
    @MockitoBean private PasswordResetService passwordResetService;
    @MockitoBean private FeedService feedService;
    @MockitoBean private FeedClickService feedClickService;
    @MockitoBean private FeedCollectService feedCollectService;
    @MockitoBean private ClusterService clusterService;
    @MockitoBean private UserClusterService userClusterService;
    @MockitoBean private ItemService itemService;
    @MockitoBean private ItemAccuseService itemAccuseService;
    @MockitoBean private MemeService memeService;
    @MockitoBean private MemeAccuseService memeAccuseService;
    @MockitoBean private MemeModerationService memeModerationService;
    @MockitoBean private MemeCommentService memeCommentService;
    @MockitoBean private MemeEmbeddingService memeEmbeddingService;
    @MockitoBean private MemeInterpretationService memeInterpretationService;
    @MockitoBean private MemeCreateService memeCreateService;
    @MockitoBean private MemeThumbnailService memeThumbnailService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private PointService pointService;
    @MockitoBean private PointChargeService pointChargeService;
    @MockitoBean private RankingEditService rankingEditService;
    @MockitoBean private RankingService rankingService;
    @MockitoBean private RankingThumbnailService rankingThumbnailService;
    @MockitoBean private RatingService ratingService;
    @MockitoBean private ChatService chatService;
    @MockitoBean private ChatAnswerService chatAnswerService;
    @MockitoBean private RatingAccuseService ratingAccuseService;
    @MockitoBean private MemberFurtherService memberFurtherService;
    @MockitoBean private MemberService memberService;
    @MockitoBean private MypageService mypageService;
    @MockitoBean private ActivityService activityService;
    @MockitoBean private SaveService saveService;

    @Test
    @DisplayName("모든 API 경로의 공개 여부가 정해져 있다")
    void 모든_경로의_공개_여부가_정해져_있다() {
        Set<String> undecided = new TreeSet<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (pattern.equals("/error")) {
                    continue;
                }
                boolean decided = ACCESS.keySet().stream().anyMatch(base -> pattern.equals(base) || pattern.startsWith(base + "/"));
                if (!decided) {
                    undecided.add(pattern);
                }
            }
        }
        assertThat(undecided)
                .as("공개 여부가 정해지지 않은 경로. SecurityConfig와 이 테스트의 ACCESS에 추가한다")
                .isEmpty();
    }

    @Test
    @DisplayName("공개 경로는 로그인 없이 허용하고, 나머지는 로그인을 요구한다")
    void 공개_경로만_로그인_없이_허용한다() throws Exception {
        for (Map.Entry<String, Boolean> entry : ACCESS.entrySet()) {
            String path = entry.getKey() + "/1";
            int status = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();
            boolean rejected = status == 401 || status == 403;
            if (entry.getValue()) {
                assertThat(rejected).as("%s는 로그인 없이 허용해야 하는데 %d 응답", path, status).isFalse();
            } else {
                assertThat(rejected).as("%s는 로그인을 요구해야 하는데 %d 응답", path, status).isTrue();
            }
        }
    }

    @Test
    @DisplayName("공개 경로도 쓰기(POST·PUT·PATCH·DELETE)는 로그인을 요구한다")
    void 공개_경로의_쓰기는_로그인을_요구한다() throws Exception {
        for (String base : ACCESS.keySet()) {
            if (base.equals(AUTH)) {
                continue;
            }
            for (String path : List.of(base, base + "/1")) {
                for (HttpMethod method : WRITE_METHODS) {
                    int status = mockMvc.perform(request(method, path)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{}"))
                            .andReturn().getResponse().getStatus();
                    assertThat(status).as("%s %s는 로그인 없이 막혀야 하는데 %d 응답", method, path, status)
                            .isEqualTo(401);
                }
            }
        }
    }

    @Test
    @DisplayName("/api/auth는 공개지만 GET /api/auth/me만은 로그인을 요구한다")
    void 내_정보는_로그인을_요구한다() throws Exception {
        int status = mockMvc.perform(get(AUTH + "/me")).andReturn().getResponse().getStatus();
        assertThat(status).as("GET /api/auth/me는 로그인 없이 막혀야 하는데 %d 응답", status).isEqualTo(401);
    }

    @Test
    @DisplayName("/api/auth는 공개지만 PATCH /api/auth/password만은 로그인을 요구한다")
    void 비밀번호_변경은_로그인을_요구한다() throws Exception {
        int status = mockMvc.perform(patch(AUTH + "/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"password123\",\"newPassword\":\"newpassword456\"}"))
                .andReturn().getResponse().getStatus();
        assertThat(status).as("PATCH /api/auth/password는 로그인 없이 막혀야 하는데 %d 응답", status).isEqualTo(401);
    }

    @Test
    @DisplayName("비밀번호 찾기(POST /api/auth/password-reset, /confirm)는 로그인 없이 부를 수 있다")
    void 비밀번호_찾기는_공개() throws Exception {
        int request = mockMvc.perform(post(AUTH + "/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.com\"}"))
                .andReturn().getResponse().getStatus();
        assertThat(request).as("POST /api/auth/password-reset 응답").isEqualTo(204);

        int confirm = mockMvc.perform(post(AUTH + "/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"newPassword\":\"newpassword456\"}"))
                .andReturn().getResponse().getStatus();
        assertThat(confirm).as("POST /api/auth/password-reset/confirm 응답").isEqualTo(204);
    }

    @Test
    @DisplayName("POST /api/auth/withdraw는 로그인을 요구하고, POST /api/auth/restore는 누구나 부를 수 있다")
    void 탈퇴는_로그인_복구는_공개() throws Exception {
        int withdraw = mockMvc.perform(post(AUTH + "/withdraw")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"password123\"}"))
                .andReturn().getResponse().getStatus();
        assertThat(withdraw).as("POST /api/auth/withdraw는 로그인 없이 막혀야 하는데 %d 응답", withdraw).isEqualTo(401);

        int restore = mockMvc.perform(post(AUTH + "/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.com\",\"password\":\"password123\",\"rememberMe\":false}"))
                .andReturn().getResponse().getStatus();
        assertThat(restore).as("POST /api/auth/restore는 공개라 401·403이면 안 되는데 %d 응답", restore)
                .isNotIn(401, 403);
    }

    @Test
    @DisplayName("피드 목록·플랫폼 목록·키워드 목록만 로그인 없이 보고, 그 쓰기와 아래 경로, 클릭 기록, 회원 클러스터 검색·설정, "
            + "관리자 피드 API(클러스터 목록, 썸네일 정리)는 로그인을 요구한다")
    void 피드_목록_플랫폼_키워드만_로그인_없이_본다() throws Exception {
        int list = mockMvc.perform(get("/api/feeds")).andReturn().getResponse().getStatus();
        assertThat(list).as("GET /api/feeds는 공개라 401·403이면 안 되는데 %d 응답", list).isNotIn(401, 403);
        int typed = mockMvc.perform(get("/api/feeds").param("type", "short")).andReturn().getResponse().getStatus();
        assertThat(typed).as("GET /api/feeds?type=short는 공개라 401·403이면 안 되는데 %d 응답", typed).isNotIn(401, 403);
        // 플랫폼 목록과 키워드 목록은 정확히 그 경로의 GET만 연다(/** 없이)
        for (String path : List.of("/api/feeds/categories", "/api/feeds/clusters/preview")) {
            int open = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();
            assertThat(open).as("GET %s는 공개라 200이어야 하는데 %d 응답", path, open).isEqualTo(200);
            int below = mockMvc.perform(get(path + "/1")).andReturn().getResponse().getStatus();
            assertThat(below).as("GET %s/1은 로그인 없이 막혀야 하는데 %d 응답", path, below).isEqualTo(401);
            for (HttpMethod method : WRITE_METHODS) {
                int write = mockMvc.perform(request(method, path)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                        .andReturn().getResponse().getStatus();
                assertThat(write).as("%s %s는 로그인 없이 막혀야 하는데 %d 응답", method, path, write).isEqualTo(401);
            }
        }
        int click = mockMvc.perform(post("/api/feeds/1/clicks")).andReturn().getResponse().getStatus();
        assertThat(click).as("POST /api/feeds/1/clicks는 로그인 없이 막혀야 하는데 %d 응답", click).isEqualTo(401);

        int search = mockMvc.perform(get("/api/feeds/clusters").param("q", "축구")).andReturn().getResponse().getStatus();
        assertThat(search).as("GET /api/feeds/clusters는 로그인 없이 막혀야 하는데 %d 응답", search).isEqualTo(401);
        int mine = mockMvc.perform(get("/api/feeds/clusters/me")).andReturn().getResponse().getStatus();
        assertThat(mine).as("GET /api/feeds/clusters/me는 로그인 없이 막혀야 하는데 %d 응답", mine).isEqualTo(401);
        int replace = mockMvc.perform(put("/api/feeds/clusters/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clusterIds\":[]}")).andReturn().getResponse().getStatus();
        assertThat(replace).as("PUT /api/feeds/clusters/me는 로그인 없이 막혀야 하는데 %d 응답", replace).isEqualTo(401);

        int clusters = mockMvc.perform(get("/api/admin/feeds/clusters")).andReturn().getResponse().getStatus();
        assertThat(clusters).as("GET /api/admin/feeds/clusters는 로그인 없이 막혀야 하는데 %d 응답", clusters)
                .isEqualTo(401);
        for (String path : List.of("/api/admin/feeds/clusters/open-all", "/api/admin/feeds/clusters/close-all")) {
            int bulk = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andReturn().getResponse().getStatus();
            assertThat(bulk).as("POST %s는 로그인 없이 막혀야 하는데 %d 응답", path, bulk).isEqualTo(401);
        }
        for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.POST)) {
            int cleanup = mockMvc.perform(request(method, "/api/admin/feeds/thumbnails/cleanup"))
                    .andReturn().getResponse().getStatus();
            assertThat(cleanup).as("%s /api/admin/feeds/thumbnails/cleanup은 로그인 없이 막혀야 하는데 %d 응답", method,
                    cleanup).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("POST /api/points/webhook만 로그인 없이 부를 수 있고, 같은 주소의 다른 메서드와 충전 API는 로그인을 요구한다")
    void 결제_웹훅만_로그인_없이_부를_수_있다() throws Exception {
        int webhook = mockMvc.perform(post("/api/points/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getStatus();
        assertThat(webhook).as("POST /api/points/webhook은 공개라 401·403이면 안 되는데 %d 응답", webhook)
                .isNotIn(401, 403);

        for (HttpMethod method : List.of(HttpMethod.GET, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            int status = mockMvc.perform(request(method, "/api/points/webhook")).andReturn().getResponse().getStatus();
            assertThat(status).as("%s /api/points/webhook은 로그인 없이 막혀야 하는데 %d 응답", method, status)
                    .isEqualTo(401);
        }
        for (String path : List.of("/api/points/charges", "/api/points/charges/confirm")) {
            int status = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andReturn().getResponse().getStatus();
            assertThat(status).as("POST %s는 로그인 없이 막혀야 하는데 %d 응답", path, status).isEqualTo(401);
        }
    }
}
