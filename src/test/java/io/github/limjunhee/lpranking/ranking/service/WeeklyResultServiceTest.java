package io.github.limjunhee.lpranking.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.config.ClockConfig;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.service.LeaguePlayerService;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.player.service.ScoreCalculator;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.ranking.dto.WeeklyResultResponse;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * 주 결과 확정과 지난 기록 (T4-13). 테스트 DB를 쓰고 테스트마다 롤백한다. Riot은 부르지 않는다.
 * "지금"은 2026-12-09(수) 14:00으로 고정한다. 리그는 2026-11-18(수)에 만든 것으로 바꿔 둔다(만든 시각은 자동 기록이라 SQL로 고침).
 * 그래서 확정할 주는 11-16, 11-23, 11-30 세 주이고, 이번 주(12-07)는 확정하지 않는다.
 *
 * 플레이어 A(11-18 등록): 11-15 골드1 0 → 11-20 골드1 50 → 11-25 플래4 10 → 12-02 플래4 60
 * 플레이어 B(11-26 등록): 11-27 실버1 0 → 12-01 실버1 40
 * 플레이어 C(12-08 등록, 이번 주): 지난 주들에는 들어가지 않는다
 */
@SpringBootTest
@Transactional
class WeeklyResultServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 14, 0);
    private static final LocalDateTime W1 = LocalDateTime.of(2026, 11, 16, 0, 0);
    private static final LocalDateTime W2 = LocalDateTime.of(2026, 11, 23, 0, 0);
    private static final LocalDateTime W3 = LocalDateTime.of(2026, 11, 30, 0, 0);

    @Autowired
    private WeeklyResultService weeklyResultService;
    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeaguePlayerService leaguePlayerService;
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
    private UserRepository userRepository;
    @Autowired
    private ScoreCalculator scoreCalculator;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private Clock clock;
    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private Long leagueId;
    private Player a;
    private Player b;

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(NOW.atZone(ClockConfig.SEOUL).toInstant());
        given(clock.getZone()).willReturn(ClockConfig.SEOUL);

        owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        leagueId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("우리 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE)).id();
        a = addPlayer("에이", LocalDateTime.of(2026, 11, 18, 12, 0));
        b = addPlayer("비", LocalDateTime.of(2026, 11, 26, 12, 0));
        addPlayer("씨", LocalDateTime.of(2026, 12, 8, 12, 0));

        snapshot(a, Tier.GOLD, Division.I, 0, LocalDateTime.of(2026, 11, 15, 20, 0));
        snapshot(a, Tier.GOLD, Division.I, 50, LocalDateTime.of(2026, 11, 20, 20, 0));
        snapshot(a, Tier.PLATINUM, Division.IV, 10, LocalDateTime.of(2026, 11, 25, 20, 0));
        snapshot(a, Tier.PLATINUM, Division.IV, 60, LocalDateTime.of(2026, 12, 2, 20, 0));
        snapshot(b, Tier.SILVER, Division.I, 0, LocalDateTime.of(2026, 11, 27, 20, 0));
        snapshot(b, Tier.SILVER, Division.I, 40, LocalDateTime.of(2026, 12, 1, 20, 0));

        jdbcTemplate.update("update leagues set created_at = ? where id = ?", LocalDateTime.of(2026, 11, 18, 10, 0), leagueId);
        entityManager.flush();
        entityManager.clear();
    }

    /** Riot 없이 플레이어를 만들어 리그에 등록하고, 등록 시각을 정해 둔다 */
    private Player addPlayer(String gameName, LocalDateTime addedAt) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        League league = leagueRepository.findById(leagueId).orElseThrow();
        LeaguePlayer leaguePlayer = leaguePlayerRepository.saveAndFlush(LeaguePlayer.of(league, player, owner));
        jdbcTemplate.update("update league_players set added_at = ? where id = ?", addedAt, leaguePlayer.getId());
        return player;
    }

    private void snapshot(Player player, Tier tier, Division division, int lp, LocalDateTime capturedAt) {
        rankSnapshotRepository.save(RankSnapshot.soloRank(player, tier, division, lp, 10, 10,
                scoreCalculator.calculate(tier, division, lp), capturedAt));
    }

    private WeeklyResultResponse result(LocalDate weekStart) {
        return weeklyResultService.getResult(owner.getId(), leagueId, weekStart);
    }

    private static List<String> riotIds(WeeklyResultResponse response) {
        return response.rankings().stream().map(RankingEntryResponse::riotId).toList();
    }

    @Test
    @DisplayName("리그를 만든 주부터 지난주까지 빠진 주를 모두 확정한다(이번 주는 안 함). 다시 돌리면 0개")
    void finalizeMissingWeeks_fillsEveryFinishedWeek() {
        // 테스트 DB에 다른 테스트가 남긴 리그가 있으면 그 주도 함께 확정되므로 "적어도 3"으로 보고, 이 리그는 정확히 확인한다
        assertThat(weeklyResultService.finalizeMissingWeeks()).isGreaterThanOrEqualTo(3);

        assertThat(weeklyResultRepository.findWeekStartsByLeagueId(leagueId)).containsExactly(W1, W2, W3);
        assertThat(weeklyResultService.finalizeMissingWeeks()).isZero();
    }

    @Test
    @DisplayName("각 주는 그 주가 끝나기 전에 등록된 플레이어만, 이번 주 랭킹과 같은 규칙으로 계산한다")
    void eachWeekUsesItsOwnWindow() {
        weeklyResultService.finalizeMissingWeeks();

        WeeklyResultResponse w1 = result(W1.toLocalDate());
        assertThat(riotIds(w1)).containsExactly("에이#KR1");
        assertThat(w1.rankings().get(0).weeklyDelta()).isEqualTo(50);

        WeeklyResultResponse w2 = result(W2.toLocalDate());
        assertThat(riotIds(w2)).containsExactly("에이#KR1", "비#KR1");
        assertThat(w2.rankings().get(0).weeklyDelta()).isEqualTo(60);
        assertThat(w2.rankings().get(0).tierDisplay()).isEqualTo("플래티넘 4 10LP");
        assertThat(w2.rankings().get(1).weeklyDelta()).isZero();

        WeeklyResultResponse w3 = result(W3.toLocalDate());
        assertThat(riotIds(w3)).containsExactly("에이#KR1", "비#KR1");
        assertThat(w3.rankings()).extracting(RankingEntryResponse::weeklyDelta).containsExactly(50, 40);
        assertThat(w3.rankings()).extracting(RankingEntryResponse::rank).containsExactly(1, 2);
        assertThat(w3.weekEnd()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(w3.rankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
    }

    @Test
    @DisplayName("그 주가 끝날 때까지 기록이 없던 플레이어는 '배치 전'으로 맨 뒤에 남는다")
    void playerWithoutRecordsIsUnranked() {
        addPlayer("기록없음", LocalDateTime.of(2026, 11, 24, 9, 0));
        entityManager.flush();
        entityManager.clear();

        weeklyResultService.finalizeMissingWeeks();

        RankingEntryResponse last = result(W2.toLocalDate()).rankings().getLast();
        assertThat(last.riotId()).isEqualTo("기록없음#KR1");
        assertThat(last.status()).isEqualTo(RankingStatus.UNRANKED);
        assertThat(last.rank()).isNull();
        assertThat(last.tierDisplay()).isEqualTo("배치 전");
    }

    @Test
    @DisplayName("확정한 뒤에는 Riot ID가 바뀌거나, 플레이어가 지워지거나, 랭킹 방식이 바뀌어도 지난 기록은 그대로다")
    void finalizedResultsDoNotChange() {
        weeklyResultService.finalizeMissingWeeks();

        playerRepository.findById(a.getId()).orElseThrow().updateRiotId("새이름", "KR2");
        leaguePlayerService.removePlayer(owner.getId(), leagueId, b.getId());
        leagueService.updateSettings(owner.getId(), leagueId,
                new LeagueSettingsRequest("우리 리그", RankingMode.TIER, LeagueVisibility.PRIVATE));
        entityManager.flush();
        entityManager.clear();

        WeeklyResultResponse w3 = result(W3.toLocalDate());
        assertThat(riotIds(w3)).containsExactly("에이#KR1", "비#KR1");
        assertThat(w3.rankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
    }

    @Test
    @DisplayName("날짜가 없으면 가장 최근 주, 주 중간 날짜는 그 주로. 앞·뒤 주를 함께 준다")
    void getResult_navigation() {
        weeklyResultService.finalizeMissingWeeks();

        WeeklyResultResponse latest = result(null);
        assertThat(latest.weekStart()).isEqualTo(W3.toLocalDate());
        assertThat(latest.previousWeekStart()).isEqualTo(W2.toLocalDate());
        assertThat(latest.nextWeekStart()).isNull();

        WeeklyResultResponse middle = result(LocalDate.of(2026, 11, 26));
        assertThat(middle.weekStart()).isEqualTo(W2.toLocalDate());
        assertThat(middle.previousWeekStart()).isEqualTo(W1.toLocalDate());
        assertThat(middle.nextWeekStart()).isEqualTo(W3.toLocalDate());

        assertThat(result(W1.toLocalDate()).previousWeekStart()).isNull();
    }

    @Test
    @DisplayName("확정된 주가 없거나 없는 주를 찾으면 404, 리그 멤버가 아니면(비공개) 403")
    void getResult_rejected() {
        assertThatThrownBy(() -> result(null))
                .extracting("errorCode").isEqualTo(ErrorCode.WEEKLY_RESULT_NOT_FOUND);

        weeklyResultService.finalizeMissingWeeks();
        assertThatThrownBy(() -> result(LocalDate.of(2026, 12, 7)))
                .extracting("errorCode").isEqualTo(ErrorCode.WEEKLY_RESULT_NOT_FOUND);

        User outsider = userRepository.save(User.create("outsider@example.com", "not-used", "외부인"));
        assertThatThrownBy(() -> weeklyResultService.getResult(outsider.getId(), leagueId, null))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("리그를 지우면 확정 기록도 함께 지워진다")
    void deleteLeague_removesResults() {
        weeklyResultService.finalizeMissingWeeks();

        leagueService.deleteLeague(owner.getId(), leagueId);

        assertThat(weeklyResultRepository.findWeekStartsByLeagueId(leagueId)).isEmpty();
    }
}
