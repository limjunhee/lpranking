package io.github.limjunhee.lpranking.league.controller;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * 참가 신청·멤버 목록 API (T4-6). 실제 보안 필터를 거친다.
 */
@SpringBootTest
@Transactional
class JoinRequestControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private LeagueService leagueService;

    private MockMvc mockMvc;
    private Cookie ownerCookie;
    private Cookie applicantCookie;
    private long leagueId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        User owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        User applicant = userRepository.save(User.create("applicant@example.com", "not-used", "신청자"));
        ownerCookie = cookieOf(owner);
        applicantCookie = cookieOf(applicant);
        leagueId = leagueService.createLeague(owner.getId(), new LeagueCreateRequest(
                "승인 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC, JoinPolicy.APPROVAL)).id();
    }

    private Cookie cookieOf(User user) {
        return new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(user.getId()));
    }

    private long requestJoin() throws Exception {
        String body = mockMvc.perform(post("/api/leagues/{id}/join-requests", leagueId).cookie(applicantCookie))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nickname").value("신청자"))
                .andExpect(jsonPath("$.requestedAt").isString())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(body, "$.requestId")).longValue();
    }

    @Test
    @DisplayName("승인 리그: 바로 참가 403 JOIN_APPROVAL_REQUIRED → 신청 201 → 다시 신청 409 → 상세 requestPending·리그 찾기 requested")
    void requestFlow() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/join", leagueId).cookie(applicantCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("JOIN_APPROVAL_REQUIRED"));

        requestJoin();

        mockMvc.perform(post("/api/leagues/{id}/join-requests", leagueId).cookie(applicantCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REQUESTED"));
        mockMvc.perform(get("/api/leagues/{id}", leagueId).cookie(applicantCookie))
                .andExpect(jsonPath("$.joinPolicy").value("APPROVAL"))
                .andExpect(jsonPath("$.requestPending").value(true));
        mockMvc.perform(get("/api/leagues/public").cookie(applicantCookie))
                .andExpect(jsonPath("$.leagues[0].joinPolicy").value("APPROVAL"))
                .andExpect(jsonPath("$.leagues[0].requested").value(true));
        mockMvc.perform(get("/api/leagues").cookie(ownerCookie))
                .andExpect(jsonPath("$[0].pendingRequestCount").value(1));
    }

    @Test
    @DisplayName("리그장: 목록 200 → 승인 204 → 신청자가 멤버, 멤버 목록에 리그장·신청자 순서")
    void approveFlow() throws Exception {
        long requestId = requestJoin();

        mockMvc.perform(get("/api/leagues/{id}/join-requests", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].requestId").value(requestId))
                .andExpect(jsonPath("$[0].email").doesNotExist());
        mockMvc.perform(post("/api/leagues/{id}/join-requests/{rid}/approve", leagueId, requestId).cookie(ownerCookie))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/leagues/{id}/members", leagueId).cookie(applicantCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nickname").value("리그장"))
                .andExpect(jsonPath("$[0].owner").value(true))
                .andExpect(jsonPath("$[1].nickname").value("신청자"))
                .andExpect(jsonPath("$[1].owner").value(false))
                .andExpect(jsonPath("$[1].email").doesNotExist());
    }

    @Test
    @DisplayName("거절 204·취소 204, 리그장이 아니면 목록 403, 신청이 없으면 취소 404, 멤버가 아니면 멤버 목록 403")
    void rejectCancelAndPermissions() throws Exception {
        long requestId = requestJoin();

        mockMvc.perform(get("/api/leagues/{id}/join-requests", leagueId).cookie(applicantCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        mockMvc.perform(get("/api/leagues/{id}/members", leagueId).cookie(applicantCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_MEMBER"));
        mockMvc.perform(delete("/api/leagues/{id}/join-requests/{rid}", leagueId, requestId).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/leagues/{id}/join-requests/me", leagueId).cookie(applicantCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOIN_REQUEST_NOT_FOUND"));

        requestJoin();
        mockMvc.perform(delete("/api/leagues/{id}/join-requests/me", leagueId).cookie(applicantCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}/join-requests", leagueId).cookie(ownerCookie))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("설정 변경으로 참가 방식을 바꾸면 응답에 반영, 바로 참가 리그에 신청하면 400 JOIN_REQUEST_NOT_NEEDED")
    void settingsJoinPolicy() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/leagues/{id}/settings", leagueId).cookie(ownerCookie)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("""
                                { "name": "승인 리그", "rankingMode": "WEEKLY_GAIN", "visibility": "PUBLIC", "joinPolicy": "OPEN" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinPolicy").value("OPEN"));
        mockMvc.perform(post("/api/leagues/{id}/join-requests", leagueId).cookie(applicantCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("JOIN_REQUEST_NOT_NEEDED"));
    }
}
