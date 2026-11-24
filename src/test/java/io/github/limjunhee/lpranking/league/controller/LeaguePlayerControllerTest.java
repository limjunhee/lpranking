package io.github.limjunhee.lpranking.league.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * 리그 플레이어 API 테스트 (명세 §8.3). 실제 보안 필터 체인을 그대로 거친다.
 * Riot API는 @MockitoBean 가짜 객체로 바꿔서 실제로 부르지 않는다 (명세 §0 규칙 7).
 */
@SpringBootTest
@Transactional
class LeaguePlayerControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private MockMvc mockMvc;
    private Cookie ownerCookie;
    private Cookie memberCookie;
    private Cookie outsiderCookie;
    private long leagueId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        ownerCookie = loginCookie("owner@example.com", "리그장");
        memberCookie = loginCookie("member@example.com", "멤버");
        outsiderCookie = loginCookie("outsider@example.com", "외부인");

        // 리그장이 리그를 만들고, 멤버가 초대 코드로 참가한다
        String body = mockMvc.perform(post("/api/leagues").cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                { "name": "우리 리그" }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        leagueId = ((Number) JsonPath.read(body, "$.id")).longValue();
        String inviteCode = JsonPath.read(body, "$.inviteCode");
        mockMvc.perform(post("/api/leagues/join").cookie(memberCookie)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                { "inviteCode": "%s" }
                                """.formatted(inviteCode)))
                .andExpect(status().isOk());

        given(riotApiClient.getAccountByRiotId(eq("Hide on bush"), eq("KR1"), any()))
                .willReturn(new RiotAccountResponse("puuid-faker", "Hide on bush", "KR1"));
    }

    private Cookie loginCookie(String email, String nickname) {
        User user = userRepository.save(User.create(email, "not-used-in-league-test", nickname));
        return new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(user.getId()));
    }

    private ResultActions register(Cookie cookie, String gameName, String tagLine) throws Exception {
        String json = """
                { "gameName": "%s", "tagLine": "%s" }
                """.formatted(gameName, tagLine);
        var request = post("/api/leagues/{leagueId}/players", leagueId)
                .contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(cookie == null ? request : request.cookie(cookie));
    }

    private long registerPlayerId(Cookie cookie, String gameName, String tagLine) throws Exception {
        String body = register(cookie, gameName, tagLine).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(body, "$.playerId")).longValue();
    }

    // ===== 등록 =====

    @Test
    @DisplayName("멤버가 Riot ID를 등록하면 201, 이후 리그 상세의 players와 목록의 playerCount에 반영된다")
    void register_201() throws Exception {
        long playerId = registerPlayerId(memberCookie, "Hide on bush", "KR1");

        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.players.length()").value(1))
                .andExpect(jsonPath("$.players[0].playerId").value(playerId))
                .andExpect(jsonPath("$.players[0].riotId").value("Hide on bush#KR1"));
        mockMvc.perform(get("/api/leagues").cookie(memberCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].playerCount").value(1));
    }

    @Test
    @DisplayName("등록 응답은 { playerId, riotId } 형식이다 (명세 §8.3)")
    void register_responseShape() throws Exception {
        register(memberCookie, "Hide on bush", "KR1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.playerId").isNumber())
                .andExpect(jsonPath("$.riotId").value("Hide on bush#KR1"));
    }

    @Test
    @DisplayName("게임 이름이 20자를 넘거나 태그가 비었으면 400 INVALID_INPUT, 로그인하지 않으면 401")
    void register_400_and_401() throws Exception {
        register(memberCookie, "가".repeat(21), "KR1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        register(memberCookie, "Hide on bush", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        register(memberCookie, "Hide on bush", "K".repeat(11))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        register(null, "Hide on bush", "KR1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("리그 멤버가 아니면 403 NOT_LEAGUE_MEMBER")
    void register_403_outsider() throws Exception {
        register(outsiderCookie, "Hide on bush", "KR1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_MEMBER"));
    }

    @Test
    @DisplayName("같은 플레이어를 다시 등록하면 409 PLAYER_ALREADY_REGISTERED")
    void register_409_duplicate() throws Exception {
        registerPlayerId(memberCookie, "Hide on bush", "KR1");

        register(ownerCookie, "Hide on bush", "KR1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAYER_ALREADY_REGISTERED"))
                .andExpect(jsonPath("$.message").value("이미 등록된 플레이어입니다."));
    }

    @Test
    @DisplayName("Riot에 없는 계정이면 404 RIOT_ACCOUNT_NOT_FOUND, Riot 호출 한도면 503 RIOT_RATE_LIMITED")
    void register_riotErrors() throws Exception {
        given(riotApiClient.getAccountByRiotId(eq("없는사람"), anyString(), any()))
                .willThrow(new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND));
        given(riotApiClient.getAccountByRiotId(eq("바쁜시간"), anyString(), any()))
                .willThrow(new RiotApiException(ErrorCode.RIOT_RATE_LIMITED));

        register(memberCookie, "없는사람", "KR1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RIOT_ACCOUNT_NOT_FOUND"));
        register(memberCookie, "바쁜시간", "KR1")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("RIOT_RATE_LIMITED"));
    }

    @Test
    @DisplayName("같은 사용자가 1분 안에 6번째로 등록하면 429 REGISTER_RATE_LIMITED, 공통 에러 형식 (T4-2)")
    void register_429_rateLimited() throws Exception {
        given(riotApiClient.getAccountByRiotId(anyString(), anyString(), any()))
                .willAnswer(invocation -> new RiotAccountResponse(
                        "puuid-" + invocation.getArgument(0), invocation.getArgument(0), invocation.getArgument(1)));
        for (int i = 1; i <= 5; i++) {
            register(memberCookie, "친구" + i, "KR1").andExpect(status().isCreated());
        }

        register(memberCookie, "친구6", "KR1")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("REGISTER_RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("등록 요청이 너무 많습니다. 1분 후 다시 시도해 주세요."));
    }

    // ===== 등록 해제 =====

    @Test
    @DisplayName("리그장이 등록을 해제하면 204, 이후 리그 상세의 players가 비어 있다")
    void remove_204_byOwner() throws Exception {
        long playerId = registerPlayerId(memberCookie, "Hide on bush", "KR1");

        mockMvc.perform(delete("/api/leagues/{leagueId}/players/{playerId}", leagueId, playerId).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(jsonPath("$.players").isEmpty());
    }

    @Test
    @DisplayName("리그장이 아니면 해제할 수 없고(403 NOT_LEAGUE_OWNER), 등록되지 않은 플레이어는 404 PLAYER_NOT_IN_LEAGUE")
    void remove_403_and_404() throws Exception {
        long playerId = registerPlayerId(memberCookie, "Hide on bush", "KR1");

        mockMvc.perform(delete("/api/leagues/{leagueId}/players/{playerId}", leagueId, playerId).cookie(memberCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        mockMvc.perform(delete("/api/leagues/{leagueId}/players/{playerId}", leagueId, Long.MAX_VALUE).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLAYER_NOT_IN_LEAGUE"));
    }

    @Test
    @DisplayName("플레이어가 등록된 리그도 리그장이 삭제하면 204 (league_players를 먼저 지워 외래 키에 걸리지 않음)")
    void deleteLeague_withPlayers() throws Exception {
        registerPlayerId(memberCookie, "Hide on bush", "KR1");

        mockMvc.perform(delete("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(ownerCookie))
                .andExpect(status().isNotFound());
    }
}
