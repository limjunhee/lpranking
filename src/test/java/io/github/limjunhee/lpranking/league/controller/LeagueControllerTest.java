package io.github.limjunhee.lpranking.league.controller;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * 리그 API 테스트 (명세 §8.2). 실제 보안 필터 체인을 그대로 거친다.
 * 로그인 API를 매번 부르지 않고, JwtProvider로 토큰을 직접 만들어 access_token 쿠키로 보낸다.
 * (로그인 자체는 AuthControllerTest가 검증한다)
 */
@SpringBootTest
@Transactional
class LeagueControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;

    private MockMvc mockMvc;
    private Cookie ownerCookie;
    private Cookie outsiderCookie;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        ownerCookie = loginCookie("owner@example.com", "리그장");
        outsiderCookie = loginCookie("outsider@example.com", "외부인");
    }

    private Cookie loginCookie(String email, String nickname) {
        User user = userRepository.save(User.create(email, "not-used-in-league-test", nickname));
        return new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(user.getId()));
    }

    private ResultActions createLeague(Cookie cookie, String name) throws Exception {
        String json = """
                { "name": "%s" }
                """.formatted(name);
        var request = post("/api/leagues").contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    /** 리그를 만들고 그 id를 돌려준다 */
    private long createLeagueId(Cookie cookie, String name) throws Exception {
        String body = createLeague(cookie, name).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ===== 생성 =====

    @Test
    @DisplayName("리그를 만들면 201과 리그 정보(초대 코드, isOwner=true, 회원 1명, 플레이어 0명)를 응답한다")
    void create_201() throws Exception {
        createLeague(ownerCookie, "우리 동네 솔랭 리그")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("우리 동네 솔랭 리그"))
                .andExpect(jsonPath("$.inviteCode", matchesPattern("[A-Z0-9]{8}")))
                .andExpect(jsonPath("$.isOwner").value(true))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.playerCount").value(0))
                .andExpect(jsonPath("$.discordWebhookUrl").doesNotExist());
    }

    @Test
    @DisplayName("로그인하지 않으면 리그를 만들 수 없다 (401 UNAUTHORIZED)")
    void create_401_withoutLogin() throws Exception {
        createLeague(null, "우리 리그")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("리그 이름이 비었거나 30자를 넘으면 400 INVALID_INPUT")
    void create_400_invalidName() throws Exception {
        createLeague(ownerCookie, " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        createLeague(ownerCookie, "가".repeat(31))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("리그장인 리그가 5개면 6번째 생성은 400 LEAGUE_LIMIT_EXCEEDED")
    void create_400_limitExceeded() throws Exception {
        for (int i = 1; i <= 5; i++) {
            createLeagueId(ownerCookie, "리그 " + i);
        }
        createLeague(ownerCookie, "리그 6")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LEAGUE_LIMIT_EXCEEDED"));
    }

    // ===== 목록 =====

    @Test
    @DisplayName("내 리그 목록은 내가 참가한 리그만 응답하고, 초대 코드는 넣지 않는다")
    void list_200() throws Exception {
        createLeagueId(ownerCookie, "내 리그");
        createLeagueId(outsiderCookie, "남의 리그");

        mockMvc.perform(get("/api/leagues").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("내 리그"))
                .andExpect(jsonPath("$[0].isOwner").value(true))
                .andExpect(jsonPath("$[0].memberCount").value(1))
                .andExpect(jsonPath("$[0].playerCount").value(0))
                .andExpect(jsonPath("$[0].inviteCode").doesNotExist());
    }

    // ===== 상세 =====

    @Test
    @DisplayName("리그 멤버는 상세를 볼 수 있다 (200)")
    void detail_200() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");

        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(leagueId))
                .andExpect(jsonPath("$.name").value("우리 리그"))
                .andExpect(jsonPath("$.inviteCode", matchesPattern("[A-Z0-9]{8}")))
                .andExpect(jsonPath("$.isOwner").value(true))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.players").isEmpty());
    }

    @Test
    @DisplayName("다른 사람의 리그 상세를 보면 403 NOT_LEAGUE_MEMBER (T1-4 완료 조건)")
    void detail_403_otherLeague() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");

        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(outsiderCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_MEMBER"))
                .andExpect(jsonPath("$.message").value("리그 멤버만 접근할 수 있습니다."));
    }

    @Test
    @DisplayName("없는 리그는 404 LEAGUE_NOT_FOUND, 숫자가 아닌 id는 400 INVALID_INPUT")
    void detail_404_and_400() throws Exception {
        mockMvc.perform(get("/api/leagues/{id}", Long.MAX_VALUE).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAGUE_NOT_FOUND"));
        mockMvc.perform(get("/api/leagues/abc").cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    // ===== 삭제 =====

    @Test
    @DisplayName("다른 사람의 리그를 삭제하면 403 NOT_LEAGUE_OWNER, 리그는 그대로 남는다")
    void delete_403_otherLeague() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");

        mockMvc.perform(delete("/api/leagues/{id}", leagueId).cookie(outsiderCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("리그장이 삭제하면 204, 이후 그 리그는 404")
    void delete_204_byOwner() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");

        mockMvc.perform(delete("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAGUE_NOT_FOUND"));
    }

    // ===== 초대 코드로 참가 (T1-5) =====

    /** 리그를 만들고 그 초대 코드를 돌려준다 */
    private String createLeagueInviteCode(Cookie cookie, String name) throws Exception {
        String body = createLeague(cookie, name).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.inviteCode");
    }

    private ResultActions join(Cookie cookie, String inviteCode) throws Exception {
        String json = """
                { "inviteCode": "%s" }
                """.formatted(inviteCode);
        var request = post("/api/leagues/join").contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    @Test
    @DisplayName("초대 코드로 참가하면 200과 리그 상세를 응답하고, 이후 상세 조회가 403이 아니라 200이 된다")
    void join_200() throws Exception {
        String inviteCode = createLeagueInviteCode(ownerCookie, "우리 리그");

        String body = join(outsiderCookie, inviteCode)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("우리 리그"))
                .andExpect(jsonPath("$.inviteCode").value(inviteCode))
                .andExpect(jsonPath("$.isOwner").value(false))
                .andExpect(jsonPath("$.memberCount").value(2))
                .andExpect(jsonPath("$.players").isEmpty())
                .andExpect(jsonPath("$.discordWebhookUrl").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long leagueId = ((Number) JsonPath.read(body, "$.id")).longValue();

        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(outsiderCookie))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("소문자와 앞뒤 공백이 섞인 초대 코드도 참가된다")
    void join_200_normalized() throws Exception {
        String inviteCode = createLeagueInviteCode(ownerCookie, "우리 리그");

        join(outsiderCookie, " " + inviteCode.toLowerCase() + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteCode").value(inviteCode));
    }

    @Test
    @DisplayName("잘못된 초대 코드는 404 INVALID_INVITE_CODE (T1-5 완료 조건)")
    void join_404_invalidCode() throws Exception {
        createLeagueInviteCode(ownerCookie, "우리 리그");

        join(outsiderCookie, "NO-CODE1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVALID_INVITE_CODE"))
                .andExpect(jsonPath("$.message").value("유효하지 않은 초대 코드입니다."));
    }

    @Test
    @DisplayName("이미 참가한 리그에 다시 참가하면 409 ALREADY_JOINED, 리그장 본인도 마찬가지 (T1-5 완료 조건)")
    void join_409_alreadyJoined() throws Exception {
        String inviteCode = createLeagueInviteCode(ownerCookie, "우리 리그");
        join(outsiderCookie, inviteCode).andExpect(status().isOk());

        join(outsiderCookie, inviteCode)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_JOINED"))
                .andExpect(jsonPath("$.message").value("이미 참가한 리그입니다."));
        join(ownerCookie, inviteCode)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
    }

    @Test
    @DisplayName("초대 코드가 비었으면 400 INVALID_INPUT, 로그인하지 않으면 401 UNAUTHORIZED")
    void join_400_and_401() throws Exception {
        join(outsiderCookie, " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        join(null, "K7Q2M9XA")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    // ===== 랭킹 방식·공개 여부 (T4-4) =====

    private ResultActions putSettings(Cookie cookie, long leagueId, String json) throws Exception {
        var request = put("/api/leagues/{leagueId}/settings", leagueId)
                .contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    @Test
    @DisplayName("설정을 함께 보내 만들면 201에 rankingMode·visibility가 나오고, 안 보내면 WEEKLY_GAIN·PRIVATE")
    void create_withSettings_201() throws Exception {
        mockMvc.perform(post("/api/leagues").cookie(ownerCookie).contentType(MediaType.APPLICATION_JSON).content("""
                        { "name": "티어 리그", "rankingMode": "TIER", "visibility": "PUBLIC" }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rankingMode").value("TIER"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));

        createLeague(ownerCookie, "기본 리그")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rankingMode").value("WEEKLY_GAIN"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));

        mockMvc.perform(get("/api/leagues").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == '티어 리그')].rankingMode").value("TIER"))
                .andExpect(jsonPath("$[?(@.name == '기본 리그')].visibility").value("PRIVATE"));
    }

    @Test
    @DisplayName("없는 랭킹 방식 값으로 만들면 400 INVALID_INPUT")
    void create_400_unknownMode() throws Exception {
        mockMvc.perform(post("/api/leagues").cookie(ownerCookie).contentType(MediaType.APPLICATION_JSON).content("""
                        { "name": "리그", "rankingMode": "FASTEST" }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("리그장이 설정을 바꾸면 200과 바뀐 리그 상세, 이후 상세에도 반영된다")
    void settings_200_byOwner() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "옛 이름");

        putSettings(ownerCookie, leagueId, """
                { "name": "새 이름", "rankingMode": "TIER", "visibility": "PUBLIC" }
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(leagueId))
                .andExpect(jsonPath("$.name").value("새 이름"))
                .andExpect(jsonPath("$.rankingMode").value("TIER"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.inviteCode").isString());

        mockMvc.perform(get("/api/leagues/{leagueId}", leagueId).cookie(ownerCookie))
                .andExpect(jsonPath("$.name").value("새 이름"))
                .andExpect(jsonPath("$.rankingMode").value("TIER"));
    }

    @Test
    @DisplayName("리그장이 아니면 403 NOT_LEAGUE_OWNER, 없는 리그 404, 로그인 안 하면 401")
    void settings_403_404_401() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");
        String json = """
                { "name": "바꾸려는 이름", "rankingMode": "TIER", "visibility": "PUBLIC" }
                """;

        putSettings(outsiderCookie, leagueId, json)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        putSettings(ownerCookie, leagueId + 999, json)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAGUE_NOT_FOUND"));
        putSettings(null, leagueId, json)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("이름이 비었거나 31자, 설정 값이 빠졌거나 없는 값이면 400 INVALID_INPUT")
    void settings_400_invalid() throws Exception {
        long leagueId = createLeagueId(ownerCookie, "우리 리그");

        putSettings(ownerCookie, leagueId, """
                { "name": " ", "rankingMode": "TIER", "visibility": "PUBLIC" }
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        putSettings(ownerCookie, leagueId, """
                { "name": "%s", "rankingMode": "TIER", "visibility": "PUBLIC" }
                """.formatted("가".repeat(31))).andExpect(status().isBadRequest());
        putSettings(ownerCookie, leagueId, """
                { "name": "이름", "visibility": "PUBLIC" }
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        putSettings(ownerCookie, leagueId, """
                { "name": "이름", "rankingMode": "TIER", "visibility": "SECRET" }
                """).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }
}
