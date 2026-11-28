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

import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * 멤버 차단 API (T4-11): 내보내기의 ban=true, 차단 목록, 차단 해제. 초대 코드 새로 만들기 API (T4-12). 실제 보안 필터를 거친다.
 */
@SpringBootTest
@Transactional
class LeagueBanControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private LeagueService leagueService;

    private MockMvc mockMvc;
    private User member;
    private Cookie ownerCookie;
    private Cookie memberCookie;
    private long leagueId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        User owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        member = userRepository.save(User.create("member@example.com", "not-used", "멤버"));
        ownerCookie = new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(owner.getId()));
        memberCookie = new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(member.getId()));
        leagueId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("공개 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PUBLIC)).id();
        leagueService.joinPublicLeague(member.getId(), leagueId);
    }

    @Test
    @DisplayName("ban=true로 내보내면 204, 다시 참가하면 403 BANNED_FROM_LEAGUE, 목록에 보이고, 해제하면 다시 참가 200")
    void banListUnban() throws Exception {
        mockMvc.perform(get("/api/leagues/{id}/bans", leagueId).cookie(memberCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));

        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", leagueId, member.getId())
                        .param("ban", "true").cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/leagues/{id}/join", leagueId).cookie(memberCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("BANNED_FROM_LEAGUE"))
                .andExpect(jsonPath("$.message").value("이 리그에는 참가할 수 없습니다."));

        mockMvc.perform(get("/api/leagues/{id}/bans", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(member.getId()))
                .andExpect(jsonPath("$[0].nickname").value("멤버"))
                .andExpect(jsonPath("$[0].bannedAt").isString())
                .andExpect(jsonPath("$[0].email").doesNotExist());

        mockMvc.perform(delete("/api/leagues/{id}/bans/{userId}", leagueId, member.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/leagues/{id}/bans/{userId}", leagueId, member.getId()).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/leagues/{id}/bans/{userId}", leagueId, member.getId()).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BAN_NOT_FOUND"));
        mockMvc.perform(post("/api/leagues/{id}/join", leagueId).cookie(memberCookie))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/leagues/{id}/invite-code (T4-12): 리그장 200 새 코드, 멤버 403, 로그인 안 하면 401")
    void regenerateInviteCode() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/invite-code", leagueId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/leagues/{id}/invite-code", leagueId).cookie(memberCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        mockMvc.perform(post("/api/leagues/{id}/invite-code", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteCode").isString());
    }

    @Test
    @DisplayName("ban 없이 내보내면 차단 목록이 비어 있고 바로 다시 참가할 수 있다")
    void kickWithoutBan() throws Exception {
        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", leagueId, member.getId()).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}/bans", leagueId).cookie(ownerCookie))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/leagues/{id}/join", leagueId).cookie(memberCookie))
                .andExpect(status().isOk());
    }
}
