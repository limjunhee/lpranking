package io.github.limjunhee.lpranking.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.config.ClockConfig;
import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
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
import io.github.limjunhee.lpranking.player.service.ScoreCalculator;
import io.github.limjunhee.lpranking.ranking.dto.ScoreHistoryPoint;
import io.github.limjunhee.lpranking.ranking.dto.ScoreHistoryResponse;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 점수 이력 테스트 (명세 §8.4). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * "지금"은 2026-11-25(수) 14:00으로 고정한다(@MockitoBean Clock). 30일 기간의 시작은 2026-10-26 14:00이다.
 */
@SpringBootTest
@Transactional
class ScoreHistoryServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 25, 14, 0);
    private static final LocalDateTime FROM_30_DAYS = LocalDateTime.of(2026, 10, 26, 14, 0);
    private static final LocalDateTime FROM_7_DAYS = LocalDateTime.of(2026, 11, 18, 14, 0);

    @Autowired
    private ScoreHistoryService scoreHistoryService;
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
    private UserRepository userRepository;
    @Autowired
    private ScoreCalculator scoreCalculator;

    @MockitoBean
    private Clock clock;

    private User owner;
    private User member;
    private User outsider;
    private Long leagueId;
    private Player faker;

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(NOW.atZone(ClockConfig.SEOUL).toInstant());
        given(clock.getZone()).willReturn(ClockConfig.SEOUL);

        owner = saveUser("owner@example.com", "리그장");
        member = saveUser("member@example.com", "멤버");
        outsider = saveUser("outsider@example.com", "외부인");
        leagueId = createLeague("우리 리그");
        leagueService.joinLeague(member.getId(), new LeagueJoinRequest(
                leagueRepository.findById(leagueId).orElseThrow().getInviteCode()));
        faker = addPlayer(leagueId, "Hide on bush");
    }

    private User saveUser(String email, String nickname) {
        return userRepository.save(User.create(email, "not-used-in-ranking-test", nickname));
    }

    private Long createLeague(String name) {
        return leagueService.createLeague(owner.getId(), new LeagueCreateRequest(name)).id();
    }

    private Player addPlayer(Long targetLeagueId, String gameName) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(targetLeagueId).orElseThrow(), player, owner));
        return player;
    }

    private void snapshot(Player player, Tier tier, Division division, int lp, LocalDateTime capturedAt) {
        rankSnapshotRepository.save(RankSnapshot.soloRank(player, tier, division, lp, 10, 10,
                scoreCalculator.calculate(tier, division, lp), capturedAt));
    }

    private ScoreHistoryResponse history(int days) {
        return scoreHistoryService.getHistory(member.getId(), leagueId, faker.getId(), days);
    }

    // ===== 기록 =====

    @Test
    @DisplayName("기간 안 기록을 시간순으로, 점수와 티어 표시 글자와 함께 돌려준다")
    void inRange_ascending() {
        snapshot(faker, Tier.GOLD, Division.II, 50, LocalDateTime.of(2026, 11, 20, 21, 10));  // 일부러 나중 기록을 먼저 저장
        snapshot(faker, Tier.GOLD, Division.III, 30, LocalDateTime.of(2026, 11, 1, 10, 0));

        ScoreHistoryResponse response = history(30);

        assertThat(response.playerId()).isEqualTo(faker.getId());
        assertThat(response.riotId()).isEqualTo("Hide on bush#KR1");
        assertThat(response.history()).containsExactly(
                new ScoreHistoryPoint(LocalDateTime.of(2026, 11, 1, 10, 0), 1330, "골드 3 30LP"),
                new ScoreHistoryPoint(LocalDateTime.of(2026, 11, 20, 21, 10), 1450, "골드 2 50LP"));
    }

    @Test
    @DisplayName("기간 시작 직전의 마지막 기록을 '기간 시작 시각'의 점으로 맨 앞에 넣는다 (그보다 앞 기록은 넣지 않는다)")
    void startPoint_lastSnapshotBeforeRange() {
        snapshot(faker, Tier.SILVER, Division.I, 0, LocalDateTime.of(2026, 9, 1, 12, 0));      // 더 오래된 기록
        snapshot(faker, Tier.GOLD, Division.IV, 20, LocalDateTime.of(2026, 10, 20, 12, 0));   // 시작 직전 기록: 1220
        snapshot(faker, Tier.GOLD, Division.III, 0, LocalDateTime.of(2026, 11, 2, 12, 0));    // 기간 안: 1300

        assertThat(history(30).history()).containsExactly(
                new ScoreHistoryPoint(FROM_30_DAYS, 1220, "골드 4 20LP"),
                new ScoreHistoryPoint(LocalDateTime.of(2026, 11, 2, 12, 0), 1300, "골드 3 0LP"));
    }

    @Test
    @DisplayName("기간 동안 랭크가 안 바뀐 사람도 시작점 하나는 나온다 (그래프가 비지 않게)")
    void noChangeInRange_onlyStartPoint() {
        snapshot(faker, Tier.PLATINUM, Division.II, 40, LocalDateTime.of(2026, 9, 15, 12, 0));

        assertThat(history(30).history()).containsExactly(
                new ScoreHistoryPoint(FROM_30_DAYS, 1840, "플래티넘 2 40LP"));
    }

    @Test
    @DisplayName("기간 시작 시각에 딱 기록이 있으면 시작점을 따로 넣지 않는다 (같은 시각에 점이 두 개 생기지 않게)")
    void snapshotExactlyAtFrom_noDuplicate() {
        snapshot(faker, Tier.GOLD, Division.IV, 0, LocalDateTime.of(2026, 10, 1, 12, 0));
        snapshot(faker, Tier.GOLD, Division.IV, 60, FROM_30_DAYS);

        assertThat(history(30).history()).containsExactly(
                new ScoreHistoryPoint(FROM_30_DAYS, 1260, "골드 4 60LP"));
    }

    @Test
    @DisplayName("days를 줄이면 기간도 줄어든다 (7일: 그 전 기록은 시작점으로만)")
    void shorterDays() {
        snapshot(faker, Tier.GOLD, Division.IV, 0, LocalDateTime.of(2026, 11, 1, 12, 0));     // 1200
        snapshot(faker, Tier.GOLD, Division.IV, 50, LocalDateTime.of(2026, 11, 10, 12, 0));   // 1250: 7일 기준 시작점
        snapshot(faker, Tier.GOLD, Division.III, 10, LocalDateTime.of(2026, 11, 24, 12, 0));  // 1310

        assertThat(history(7).history()).extracting(ScoreHistoryPoint::capturedAt, ScoreHistoryPoint::score)
                .containsExactly(
                        tuple(FROM_7_DAYS, 1250),
                        tuple(LocalDateTime.of(2026, 11, 24, 12, 0), 1310));
        assertThat(history(90).history()).hasSize(3);
    }

    @Test
    @DisplayName("기록이 하나도 없으면 빈 목록")
    void noSnapshots_empty() {
        assertThat(history(30).history()).isEmpty();
    }

    @Test
    @DisplayName("지금 배치 중(UNRANKED)이어도 지난 기록은 그대로 보여 준다")
    void currentlyUnranked_stillShowsHistory() {
        snapshot(faker, Tier.DIAMOND, Division.IV, 10, LocalDateTime.of(2026, 11, 3, 12, 0));
        faker.markFetched(LocalDateTime.of(2026, 11, 25, 13, 0), false);

        assertThat(history(30).history()).extracting(ScoreHistoryPoint::tierDisplay)
                .containsExactly("다이아몬드 4 10LP");
    }

    @Test
    @DisplayName("마스터 이상은 디비전 없이 표시한다")
    void apexTier_display() {
        snapshot(faker, Tier.GRANDMASTER, null, 350, LocalDateTime.of(2026, 11, 3, 12, 0));

        assertThat(history(30).history()).extracting(ScoreHistoryPoint::tierDisplay, ScoreHistoryPoint::score)
                .containsExactly(tuple("그랜드마스터 350LP", 3150));
    }

    // ===== 권한 =====

    @Test
    @DisplayName("다른 리그에만 등록된 플레이어를 조회하면 404 PLAYER_NOT_IN_LEAGUE (T3-2 완료 조건)")
    void otherLeaguePlayer_notFound() {
        Long otherLeagueId = createLeague("다른 리그");
        Player other = addPlayer(otherLeagueId, "Other");
        snapshot(other, Tier.GOLD, Division.I, 0, LocalDateTime.of(2026, 11, 3, 12, 0));

        assertThatThrownBy(() -> scoreHistoryService.getHistory(member.getId(), leagueId, other.getId(), 30))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_NOT_IN_LEAGUE);
        // 그 리그에서는 볼 수 있다
        assertThat(scoreHistoryService.getHistory(owner.getId(), otherLeagueId, other.getId(), 30).history()).hasSize(1);
    }

    @Test
    @DisplayName("없는 플레이어 id도 같은 404 PLAYER_NOT_IN_LEAGUE (플레이어 id가 있는지 드러나지 않게)")
    void unknownPlayer_notFound() {
        assertThatThrownBy(() -> scoreHistoryService.getHistory(member.getId(), leagueId, faker.getId() + 999, 30))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_NOT_IN_LEAGUE);
    }

    @Test
    @DisplayName("리그 멤버가 아니면 403 NOT_LEAGUE_MEMBER (플레이어가 그 리그에 있어도)")
    void outsider_forbidden() {
        assertThatThrownBy(() -> scoreHistoryService.getHistory(outsider.getId(), leagueId, faker.getId(), 30))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("없는 리그면 404 LEAGUE_NOT_FOUND")
    void unknownLeague_notFound() {
        assertThatThrownBy(() -> scoreHistoryService.getHistory(member.getId(), leagueId + 999, faker.getId(), 30))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }
}
