package io.github.limjunhee.lpranking.league.controller;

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
import org.springframework.http.MediaType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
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
 * 리그 찾기·공개 리그 바로 참가·리그 나가기 API (T4-5), 멤버 내보내기 API (T4-7), 리그장 넘기기 API (T4-9). 실제 보안 필터를 거친다.
 */
@SpringBootTest
@Transactional
class PublicLeagueControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private LeagueService leagueService;

    private MockMvc mockMvc;
    private User owner;
    private User visitor;
    private Cookie ownerCookie;
    private Cookie visitorCookie;
    private long publicId;
    private long privateId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
        owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        visitor = userRepository.save(User.create("visitor@example.com", "not-used", "구경꾼"));
        ownerCookie = cookieOf(owner);
        visitorCookie = cookieOf(visitor);
        publicId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("공개 리그", RankingMode.TIER, LeagueVisibility.PUBLIC)).id();
        privateId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("비공개 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE)).id();
    }

    private Cookie cookieOf(User user) {
        return new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(user.getId()));
    }

    @Test
    @DisplayName("GET /api/leagues/public: 공개 리그만, 페이지 정보와 함께. 초대 코드는 없다")
    void publicList_200() throws Exception {
        mockMvc.perform(get("/api/leagues/public").cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leagues.length()").value(1))
                .andExpect(jsonPath("$.leagues[0].id").value(publicId))
                .andExpect(jsonPath("$.leagues[0].name").value("공개 리그"))
                .andExpect(jsonPath("$.leagues[0].rankingMode").value("TIER"))
                .andExpect(jsonPath("$.leagues[0].ownerNickname").value("리그장"))
                .andExpect(jsonPath("$.leagues[0].memberCount").value(1))
                .andExpect(jsonPath("$.leagues[0].playerCount").value(0))
                .andExpect(jsonPath("$.leagues[0].joined").value(false))
                .andExpect(jsonPath("$.leagues[0].createdAt").isString())
                .andExpect(jsonPath("$.leagues[0].inviteCode").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(get("/api/leagues/public").param("q", "없는").cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leagues.length()").value(0));
    }

    @Test
    @DisplayName("리그 찾기: page가 음수이거나 검색어가 31자면 400 INVALID_INPUT, 로그인 안 하면 401")
    void publicList_400_401() throws Exception {
        mockMvc.perform(get("/api/leagues/public").param("page", "-1").cookie(visitorCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/leagues/public").param("q", "가".repeat(31)).cookie(visitorCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/leagues/public"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("공개 리그 상세는 멤버가 아니어도 200 (isMember false, 초대 코드 null), 비공개는 403")
    void detail_publicVisible_privateForbidden() throws Exception {
        mockMvc.perform(get("/api/leagues/{id}", publicId).cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isMember").value(false))
                .andExpect(jsonPath("$.isOwner").value(false))
                .andExpect(jsonPath("$.inviteCode").isEmpty());
        mockMvc.perform(get("/api/leagues/{id}/ranking", publicId).cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rankingMode").value("TIER"));
        mockMvc.perform(get("/api/leagues/{id}", privateId).cookie(visitorCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_MEMBER"));
    }

    @Test
    @DisplayName("POST /api/leagues/{id}/join: 공개 200(멤버가 됨), 다시 409, 비공개 403 LEAGUE_NOT_PUBLIC, 없는 리그 404")
    void joinPublic() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/join", publicId).cookie(visitorCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isMember").value(true))
                .andExpect(jsonPath("$.inviteCode").isString())
                .andExpect(jsonPath("$.memberCount").value(2));
        mockMvc.perform(post("/api/leagues/{id}/join", publicId).cookie(visitorCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
        mockMvc.perform(post("/api/leagues/{id}/join", privateId).cookie(visitorCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LEAGUE_NOT_PUBLIC"))
                .andExpect(jsonPath("$.message").value("공개 리그가 아닙니다. 초대 코드로 참가해 주세요."));
        mockMvc.perform(post("/api/leagues/{id}/join", publicId + 999).cookie(visitorCookie))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/leagues/public").cookie(visitorCookie))
                .andExpect(jsonPath("$.leagues[0].joined").value(true));
    }

    @Test
    @DisplayName("DELETE /api/leagues/{id}/members/me: 멤버 204, 리그장 400 OWNER_CANNOT_LEAVE, 멤버가 아니면 403")
    void leave() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/join", publicId).cookie(visitorCookie))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/leagues/{id}/members/me", publicId).cookie(visitorCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/leagues/{id}/members/me", publicId).cookie(visitorCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_MEMBER"));
        mockMvc.perform(delete("/api/leagues/{id}/members/me", publicId).cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OWNER_CANNOT_LEAVE"));
        mockMvc.perform(get("/api/leagues").cookie(visitorCookie))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("DELETE /api/leagues/{id}/members/{userId}: 리그장 204, 다시 404 MEMBER_NOT_FOUND, 리그장 자신 400, 멤버가 하면 403, 로그인 안 하면 401")
    void kick() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/join", publicId).cookie(visitorCookie))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", publicId, owner.getId()).cookie(visitorCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", publicId, visitor.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", publicId, owner.getId()).cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CANNOT_KICK_OWNER"));

        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", publicId, visitor.getId()).cookie(ownerCookie))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/leagues/{id}/members/{userId}", publicId, visitor.getId()).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
        mockMvc.perform(get("/api/leagues").cookie(visitorCookie))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("PUT /api/leagues/{id}/owner: 리그장 204(받은 사람이 리그장), 예전 리그장 403, 자기 자신 400, 멤버 아님 404, userId 없음 400, 로그인 안 하면 401")
    void transferOwner() throws Exception {
        mockMvc.perform(post("/api/leagues/{id}/join", publicId).cookie(visitorCookie))
                .andExpect(status().isOk());
        String toVisitor = "{\"userId\":" + visitor.getId() + "}";
        String toOwner = "{\"userId\":" + owner.getId() + "}";

        mockMvc.perform(put("/api/leagues/{id}/owner", publicId).contentType(MediaType.APPLICATION_JSON).content(toVisitor))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/leagues/{id}/owner", publicId).cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(put("/api/leagues/{id}/owner", publicId).cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content(toOwner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ALREADY_OWNER"));
        mockMvc.perform(put("/api/leagues/{id}/owner", privateId).cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content(toVisitor))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));

        mockMvc.perform(put("/api/leagues/{id}/owner", publicId).cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content(toVisitor))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/leagues/{id}", publicId).cookie(visitorCookie))
                .andExpect(jsonPath("$.isOwner").value(true));
        mockMvc.perform(put("/api/leagues/{id}/owner", publicId).cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON).content(toOwner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_LEAGUE_OWNER"));
    }
}
