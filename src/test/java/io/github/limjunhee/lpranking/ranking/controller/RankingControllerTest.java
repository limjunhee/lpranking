package io.github.limjunhee.lpranking.ranking.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import io.github.limjunhee.lpranking.global.config.ClockConfig;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResult;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResultEntry;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultEntryRepository;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultRepository;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * 주간 랭킹(T3-1)·점수 이력(T3-2)·지난 기록(T4-13)·명예의 전당(T4-14) API 테스트 (명세 §8.4). 실제 보안 필터 체인을 그대로 거치고, 응답 JSON 모양을 확인한다.
 * 계산 규칙은 RankingServiceTest·ScoreHistoryServiceTest에서 자세히 확인한다. "지금"은 2026-11-25(수) 14:00으로 고정한다.
 */
@SpringBootTest
@Transactional
class RankingControllerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 25, 14, 0);

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private RankSnapshotRepository rankSnapshotRepository;
    @Autowired
    private WeeklyResultRepository weeklyResultRepository;
    @Autowired
    private WeeklyResultEntryRepository weeklyResultEntryRepository;

    @MockitoBean
    private Clock clock;

    private MockMvc mockMvc;
    private User owner;
    private Cookie ownerCookie;
    private Cookie outsiderCookie;
    private Long leagueId;

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(NOW.atZone(ClockConfig.SEOUL).toInstant());
        given(clock.getZone()).willReturn(ClockConfig.SEOUL);
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();

        owner = userRepository.save(User.create("owner@example.com", "not-used-in-ranking-test", "리그장"));
        ownerCookie = cookieOf(owner);
        outsiderCookie = cookieOf(userRepository.save(
                User.create("outsider@example.com", "not-used-in-ranking-test", "외부인")));
        leagueId = leagueService.createLeague(owner.getId(), new LeagueCreateRequest("우리 리그")).id();
    }

    private Cookie cookieOf(User user) {
        return new Cookie(CookieUtil.ACCESS_TOKEN_COOKIE, jwtProvider.createAccessToken(user.getId()));
    }

    private Player addPlayer(String gameName) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(leagueId).orElseThrow(), player, owner));
        return player;
    }

    @Test
    @DisplayName("200: 주 시작·갱신 시각·순위를 명세 형식으로 응답한다. 배치 전(UNRANKED)·수집 중(PENDING)은 null 값으로 맨 뒤에 이름순")
    void ranking_ok() throws Exception {
        Player faker = addPlayer("Hide on bush");
        rankSnapshotRepository.save(RankSnapshot.soloRank(faker, Tier.GOLD, Division.II, 50, 10, 10, 1450,
                LocalDateTime.of(2026, 11, 22, 23, 0)));
        rankSnapshotRepository.save(RankSnapshot.soloRank(faker, Tier.GOLD, Division.I, 20, 11, 10, 1520,
                LocalDateTime.of(2026, 11, 24, 21, 10)));
        faker.markFetched(LocalDateTime.of(2026, 11, 25, 13, 20), true);
        addPlayer("배치친구").markFetched(LocalDateTime.of(2026, 11, 25, 13, 20), false); // 수집했는데 솔로랭크 없음
        addPlayer("친구닉네임");                                                          // 아직 한 번도 수집 안 됨

        mockMvc.perform(get("/api/leagues/{leagueId}/ranking", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rankingMode").value("WEEKLY_GAIN"))
                .andExpect(jsonPath("$.weekStart").value("2026-11-23T00:00:00"))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-25T13:20:00"))
                .andExpect(jsonPath("$.rankings.length()").value(3))
                .andExpect(jsonPath("$.rankings[0].rank").value(1))
                .andExpect(jsonPath("$.rankings[0].playerId").value(faker.getId()))
                .andExpect(jsonPath("$.rankings[0].riotId").value("Hide on bush#KR1"))
                .andExpect(jsonPath("$.rankings[0].addedByNickname").value("리그장"))
                .andExpect(jsonPath("$.rankings[0].addedByEmail").doesNotExist())
                .andExpect(jsonPath("$.rankings[0].status").value("RANKED"))
                .andExpect(jsonPath("$.rankings[0].tierDisplay").value("골드 1 20LP"))
                .andExpect(jsonPath("$.rankings[0].tier").value("GOLD"))
                .andExpect(jsonPath("$.rankings[0].division").value("I"))
                .andExpect(jsonPath("$.rankings[0].lp").value(20))
                .andExpect(jsonPath("$.rankings[0].score").value(1520))
                .andExpect(jsonPath("$.rankings[0].weeklyDelta").value(70))
                .andExpect(jsonPath("$.rankings[1].rank").isEmpty())
                .andExpect(jsonPath("$.rankings[1].riotId").value("배치친구#KR1"))
                .andExpect(jsonPath("$.rankings[1].status").value("UNRANKED"))
                .andExpect(jsonPath("$.rankings[1].tierDisplay").value("배치 전"))
                .andExpect(jsonPath("$.rankings[1].tier").isEmpty())
                .andExpect(jsonPath("$.rankings[1].score").isEmpty())
                .andExpect(jsonPath("$.rankings[1].weeklyDelta").isEmpty())
                .andExpect(jsonPath("$.rankings[2].rank").isEmpty())
                .andExpect(jsonPath("$.rankings[2].riotId").value("친구닉네임#KR1"))
                .andExpect(jsonPath("$.rankings[2].status").value("PENDING"))
                .andExpect(jsonPath("$.rankings[2].tierDisplay").value("수집 중…"))
                .andExpect(jsonPath("$.rankings[2].addedByNickname").value("리그장"))
                .andExpect(jsonPath("$.rankings[2].weeklyDelta").isEmpty());
    }

    // ===== 점수 이력 (T3-2) =====

    @Test
    @DisplayName("이력 200: days를 생략하면 30일. 시작 직전 기록은 기간 시작 시각의 점으로 맨 앞에 온다")
    void history_ok() throws Exception {
        Player faker = addPlayer("Hide on bush");
        rankSnapshotRepository.save(RankSnapshot.soloRank(faker, Tier.GOLD, Division.III, 30, 10, 10, 1330,
                LocalDateTime.of(2026, 10, 1, 10, 0)));
        rankSnapshotRepository.save(RankSnapshot.soloRank(faker, Tier.GOLD, Division.II, 50, 11, 10, 1450,
                LocalDateTime.of(2026, 11, 2, 21, 10)));

        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId())
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.playerId").value(faker.getId()))
                .andExpect(jsonPath("$.riotId").value("Hide on bush#KR1"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].capturedAt").value("2026-10-26T14:00:00"))
                .andExpect(jsonPath("$.history[0].score").value(1330))
                .andExpect(jsonPath("$.history[0].tierDisplay").value("골드 3 30LP"))
                .andExpect(jsonPath("$.history[1].capturedAt").value("2026-11-02T21:10:00"))
                .andExpect(jsonPath("$.history[1].score").value(1450))
                .andExpect(jsonPath("$.history[1].tierDisplay").value("골드 2 50LP"));
    }

    @Test
    @DisplayName("이력 400: days가 1~90 밖이거나 숫자가 아니면 INVALID_INPUT")
    void history_invalidDays() throws Exception {
        Player faker = addPlayer("Hide on bush");
        for (String days : new String[] {"0", "-1", "91", "abc"}) {
            mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId())
                            .param("days", days).cookie(ownerCookie))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        }
        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId())
                        .param("days", "1").cookie(ownerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId())
                        .param("days", "90").cookie(ownerCookie))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("이력 404: 이 리그에 등록되지 않은 플레이어면 PLAYER_NOT_IN_LEAGUE, 403: 멤버가 아니면 NOT_LEAGUE_MEMBER, 401: 로그인 안 함")
    void history_errors() throws Exception {
        Player faker = addPlayer("Hide on bush");

        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId() + 999)
                        .cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.PLAYER_NOT_IN_LEAGUE.name()));
        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId())
                        .cookie(outsiderCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.NOT_LEAGUE_MEMBER.name()));
        mockMvc.perform(get("/api/leagues/{leagueId}/players/{playerId}/history", leagueId, faker.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("401: 로그인하지 않으면 볼 수 없다")
    void ranking_unauthorized() throws Exception {
        mockMvc.perform(get("/api/leagues/{leagueId}/ranking", leagueId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.UNAUTHORIZED.name()));
    }

    @Test
    @DisplayName("403: 리그 멤버가 아니면 NOT_LEAGUE_MEMBER")
    void ranking_forbidden() throws Exception {
        mockMvc.perform(get("/api/leagues/{leagueId}/ranking", leagueId).cookie(outsiderCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.NOT_LEAGUE_MEMBER.name()));
    }

    @Test
    @DisplayName("404: 없는 리그면 LEAGUE_NOT_FOUND")
    void ranking_notFound() throws Exception {
        mockMvc.perform(get("/api/leagues/{leagueId}/ranking", leagueId + 999).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.LEAGUE_NOT_FOUND.name()));
    }

    @Test
    @DisplayName("지난 기록 (T4-13): 확정된 주가 없으면 404, 있으면 200(주 시작~일요일, 순위표), 날짜 형식이 틀리면 400, 멤버가 아니면 403, 로그인 안 하면 401")
    void weeklyResult() throws Exception {
        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId).cookie(ownerCookie))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.WEEKLY_RESULT_NOT_FOUND.name()));

        Player faker = addPlayer("Hide on bush");
        WeeklyResult result = weeklyResultRepository.save(WeeklyResult.of(
                leagueRepository.findById(leagueId).orElseThrow(), LocalDateTime.of(2026, 11, 16, 0, 0), RankingMode.WEEKLY_GAIN));
        weeklyResultEntryRepository.save(WeeklyResultEntry.of(result, 1, faker, new RankingEntryResponse(
                1, faker.getId(), "Hide on bush#KR1", "리그장", RankingStatus.RANKED, "골드 1 50LP",
                Tier.GOLD, Division.I, 50, 1550, 30)));

        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-11-16"))
                .andExpect(jsonPath("$.weekEnd").value("2026-11-22"))
                .andExpect(jsonPath("$.rankingMode").value("WEEKLY_GAIN"))
                .andExpect(jsonPath("$.previousWeekStart").doesNotExist())
                .andExpect(jsonPath("$.rankings[0].rank").value(1))
                .andExpect(jsonPath("$.rankings[0].riotId").value("Hide on bush#KR1"))
                .andExpect(jsonPath("$.rankings[0].tierDisplay").value("골드 1 50LP"))
                .andExpect(jsonPath("$.rankings[0].weeklyDelta").value(30));
        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId).param("weekStart", "2026-11-18").cookie(ownerCookie))
                .andExpect(jsonPath("$.weekStart").value("2026-11-16"));
        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId).param("weekStart", "11월").cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_INPUT.name()));
        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId).cookie(outsiderCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/leagues/{id}/weekly-results", leagueId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("명예의 전당 (T4-14): 기록이 없으면 빈 목록 200, 있으면 우승 횟수·최고·주별 1위, 멤버가 아니면 403, 로그인 안 하면 401")
    void hallOfFame() throws Exception {
        mockMvc.perform(get("/api/leagues/{id}/hall-of-fame", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.champions.length()").value(0))
                .andExpect(jsonPath("$.weeks.length()").value(0))
                .andExpect(jsonPath("$.best").doesNotExist());

        Player faker = addPlayer("Hide on bush");
        WeeklyResult result = weeklyResultRepository.save(WeeklyResult.of(
                leagueRepository.findById(leagueId).orElseThrow(), LocalDateTime.of(2026, 11, 16, 0, 0), RankingMode.WEEKLY_GAIN));
        weeklyResultEntryRepository.save(WeeklyResultEntry.of(result, 1, faker, new RankingEntryResponse(
                1, faker.getId(), "Hide on bush#KR1", "리그장", RankingStatus.RANKED, "골드 1 50LP",
                Tier.GOLD, Division.I, 50, 1550, 30)));

        mockMvc.perform(get("/api/leagues/{id}/hall-of-fame", leagueId).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.champions[0].riotId").value("Hide on bush#KR1"))
                .andExpect(jsonPath("$.champions[0].wins").value(1))
                .andExpect(jsonPath("$.champions[0].bestDelta").value(30))
                .andExpect(jsonPath("$.best.weeklyDelta").value(30))
                .andExpect(jsonPath("$.best.weekStart").value("2026-11-16"))
                .andExpect(jsonPath("$.weeks[0].weekEnd").value("2026-11-22"))
                .andExpect(jsonPath("$.weeks[0].winners[0].riotId").value("Hide on bush#KR1"));
        mockMvc.perform(get("/api/leagues/{id}/hall-of-fame", leagueId).cookie(outsiderCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/leagues/{id}/hall-of-fame", leagueId))
                .andExpect(status().isUnauthorized());
    }
}
