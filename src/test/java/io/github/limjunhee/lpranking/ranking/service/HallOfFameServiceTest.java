package io.github.limjunhee.lpranking.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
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
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Champion;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Week;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Winner;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResult;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResultEntry;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultEntryRepository;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 명예의 전당 (T4-14). 확정된 주 결과를 저장소로 직접 만들어 두고 읽는다(확정 규칙은 WeeklyResultServiceTest에서).
 *
 * W1(11-02, 상승량 랭킹): 에이 +60, 비 +30          → 에이
 * W2(11-09, 티어 랭킹 — 표 순서는 비가 먼저): 비 +10, 에이 +80 → 에이(상승량 1위)
 * W3(11-16): 에이 +50, 비 +50, 씨 -5              → 에이·비 공동
 * W4(11-23): 에이 -10, 비 0, 씨 배치 전             → 우승자 없음
 * W5(11-30): 씨 +120 (그때 이름 "씨옛이름#KR1")     → 씨
 */
@SpringBootTest
@Transactional
class HallOfFameServiceTest {

    private static final LocalDateTime W1 = LocalDateTime.of(2026, 11, 2, 0, 0);
    private static final LocalDateTime W2 = LocalDateTime.of(2026, 11, 9, 0, 0);
    private static final LocalDateTime W3 = LocalDateTime.of(2026, 11, 16, 0, 0);
    private static final LocalDateTime W4 = LocalDateTime.of(2026, 11, 23, 0, 0);
    private static final LocalDateTime W5 = LocalDateTime.of(2026, 11, 30, 0, 0);

    @Autowired
    private HallOfFameService hallOfFameService;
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
    private WeeklyResultRepository weeklyResultRepository;
    @Autowired
    private WeeklyResultEntryRepository weeklyResultEntryRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private League league;
    private Player a;
    private Player b;
    private Player c;

    @BeforeEach
    void setUp() {
        owner = userRepository.save(User.create("owner@example.com", "not-used", "리그장"));
        Long leagueId = leagueService.createLeague(owner.getId(),
                new LeagueCreateRequest("우리 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE)).id();
        league = leagueRepository.findById(leagueId).orElseThrow();
        a = addPlayer("에이");
        b = addPlayer("비");
        c = addPlayer("씨");
    }

    private Player addPlayer(String gameName) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        leaguePlayerRepository.save(LeaguePlayer.of(league, player, owner));
        return player;
    }

    private static RankingEntryResponse ranked(int rank, Player player, String riotId, int delta) {
        return new RankingEntryResponse(rank, player.getId(), riotId, "리그장", RankingStatus.RANKED, "골드 1 0LP",
                Tier.GOLD, Division.I, 0, 1500, delta);
    }

    private static RankingEntryResponse unranked(Player player) {
        return new RankingEntryResponse(null, player.getId(), player.getRiotId(), "리그장", RankingStatus.UNRANKED,
                "배치 전", null, null, null, null, null);
    }

    private void week(LocalDateTime weekStart, RankingMode mode, Object... playersAndRows) {
        WeeklyResult result = weeklyResultRepository.save(WeeklyResult.of(league, weekStart, mode));
        for (int i = 0; i < playersAndRows.length; i += 2) {
            weeklyResultEntryRepository.save(WeeklyResultEntry.of(result, i / 2 + 1,
                    (Player) playersAndRows[i], (RankingEntryResponse) playersAndRows[i + 1]));
        }
    }

    private void fiveWeeks() {
        week(W1, RankingMode.WEEKLY_GAIN, a, ranked(1, a, "에이#KR1", 60), b, ranked(2, b, "비#KR1", 30));
        week(W2, RankingMode.TIER, b, ranked(1, b, "비#KR1", 10), a, ranked(2, a, "에이#KR1", 80));
        week(W3, RankingMode.WEEKLY_GAIN, a, ranked(1, a, "에이#KR1", 50), b, ranked(2, b, "비#KR1", 50),
                c, ranked(3, c, "씨옛이름#KR1", -5));
        week(W4, RankingMode.WEEKLY_GAIN, b, ranked(1, b, "비#KR1", 0), a, ranked(2, a, "에이#KR1", -10), c, unranked(c));
        week(W5, RankingMode.WEEKLY_GAIN, c, ranked(1, c, "씨옛이름#KR1", 120), a, ranked(2, a, "에이#KR1", 5));
    }

    private HallOfFameResponse hallOfFame() {
        return hallOfFameService.getHallOfFame(owner.getId(), league.getId());
    }

    private static Week weekOf(HallOfFameResponse response, LocalDateTime weekStart) {
        return response.weeks().stream().filter(w -> w.weekStart().equals(weekStart.toLocalDate())).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("주간 1위는 그 주 상승량 1위: 티어 랭킹 주도 상승량으로, 공동이면 모두, 0 이하인 주는 우승자 없음")
    void weeklyWinners() {
        fiveWeeks();

        HallOfFameResponse response = hallOfFame();

        assertThat(response.weeks()).extracting(Week::weekStart).containsExactly(
                W5.toLocalDate(), W4.toLocalDate(), W3.toLocalDate(), W2.toLocalDate(), W1.toLocalDate());
        assertThat(weekOf(response, W1).winners()).extracting(Winner::riotId).containsExactly("에이#KR1");
        assertThat(weekOf(response, W2).winners()).extracting(Winner::riotId, Winner::weeklyDelta)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("에이#KR1", 80));
        assertThat(weekOf(response, W3).winners()).extracting(Winner::riotId).containsExactly("에이#KR1", "비#KR1");
        assertThat(weekOf(response, W4).winners()).isEmpty();
        assertThat(weekOf(response, W5).weekEnd()).isEqualTo(LocalDate.of(2026, 12, 6));
    }

    @Test
    @DisplayName("우승 횟수 순위: 횟수 → 최고 상승량 순. 같은 플레이어는 지금 Riot ID로 묶고, 주별 기록은 그때 이름 그대로")
    void championsAndNames() {
        fiveWeeks();
        playerRepository.findById(c.getId()).orElseThrow().updateRiotId("씨", "KR1");

        HallOfFameResponse response = hallOfFame();

        assertThat(response.champions()).extracting(Champion::riotId, Champion::wins, Champion::bestDelta)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("에이#KR1", 3, 80),
                        org.assertj.core.groups.Tuple.tuple("씨#KR1", 1, 120),
                        org.assertj.core.groups.Tuple.tuple("비#KR1", 1, 50));
        assertThat(weekOf(response, W5).winners().get(0).riotId()).isEqualTo("씨옛이름#KR1");
        assertThat(response.best().riotId()).isEqualTo("씨옛이름#KR1");
        assertThat(response.best().weeklyDelta()).isEqualTo(120);
        assertThat(response.best().weekStart()).isEqualTo(W5.toLocalDate());
    }

    @Test
    @DisplayName("역대 최고가 같으면 먼저 세운 기록이 남는다")
    void bestRecord_firstOneWins() {
        week(W1, RankingMode.WEEKLY_GAIN, a, ranked(1, a, "에이#KR1", 90));
        week(W2, RankingMode.WEEKLY_GAIN, b, ranked(1, b, "비#KR1", 90));

        assertThat(hallOfFame().best().weekStart()).isEqualTo(W1.toLocalDate());
    }

    @Test
    @DisplayName("리그에서 지워진 플레이어도 명예의 전당에는 남는다")
    void removedPlayerStays() {
        fiveWeeks();

        leaguePlayerService.removePlayer(owner.getId(), league.getId(), b.getId());

        assertThat(hallOfFame().champions()).extracting(Champion::riotId).contains("비#KR1");
    }

    @Test
    @DisplayName("확정된 주가 없으면 빈 목록, 리그를 볼 수 없으면(비공개·멤버 아님) 403")
    void emptyAndForbidden() {
        HallOfFameResponse empty = hallOfFame();
        assertThat(empty.champions()).isEmpty();
        assertThat(empty.weeks()).isEmpty();
        assertThat(empty.best()).isNull();

        User outsider = userRepository.save(User.create("outsider@example.com", "not-used", "외부인"));
        assertThatThrownBy(() -> hallOfFameService.getHallOfFame(outsider.getId(), league.getId()))
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }
}
