package io.github.limjunhee.lpranking.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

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
import io.github.limjunhee.lpranking.league.dto.LeagueSettingsRequest;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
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
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 주간 랭킹 테스트 (명세 §7.2, §8.4). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * "지금"은 2026-11-25(수) 14:00으로 고정한다(@MockitoBean Clock). 그래서 주 시작은 2026-11-23(월) 00:00이다.
 * 스냅샷은 수집기를 거치지 않고 과거 시각을 직접 넣어서 만든다.
 */
@SpringBootTest
@Transactional
class RankingServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 25, 14, 0);
    private static final LocalDateTime WEEK_START = LocalDateTime.of(2026, 11, 23, 0, 0);
    private static final LocalDateTime LAST_SATURDAY = LocalDateTime.of(2026, 11, 21, 20, 0);
    private static final LocalDateTime LAST_SUNDAY = LocalDateTime.of(2026, 11, 22, 23, 50);
    private static final LocalDateTime TUESDAY = LocalDateTime.of(2026, 11, 24, 10, 0);
    private static final LocalDateTime WEDNESDAY = LocalDateTime.of(2026, 11, 25, 13, 0);

    @Autowired
    private RankingService rankingService;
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

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(NOW.atZone(ClockConfig.SEOUL).toInstant());
        given(clock.getZone()).willReturn(ClockConfig.SEOUL);

        owner = saveUser("owner@example.com", "리그장");
        member = saveUser("member@example.com", "멤버");
        outsider = saveUser("outsider@example.com", "외부인");
        leagueId = createLeague(owner, "우리 리그");
        leagueService.joinLeague(member.getId(), new LeagueJoinRequest(
                leagueRepository.findById(leagueId).orElseThrow().getInviteCode()));
    }

    private User saveUser(String email, String nickname) {
        return userRepository.save(User.create(email, "not-used-in-ranking-test", nickname));
    }

    private Long createLeague(User leagueOwner, String name) {
        return leagueService.createLeague(leagueOwner.getId(), new LeagueCreateRequest(name)).id();
    }

    /** Riot 없이 플레이어를 만들어 리그에 등록한다 */
    private Player addPlayer(Long targetLeagueId, String gameName) {
        Player player = playerRepository.save(Player.create("puuid-" + gameName, gameName, "KR1"));
        League league = leagueRepository.findById(targetLeagueId).orElseThrow();
        leaguePlayerRepository.save(LeaguePlayer.of(league, player, owner));
        return player;
    }

    /** 그 시각의 솔로랭크 스냅샷을 남긴다. 점수는 실제 계산기로 구한다 */
    private RankSnapshot snapshot(Player player, Tier tier, Division division, int lp, LocalDateTime capturedAt) {
        int score = scoreCalculator.calculate(tier, division, lp);
        return rankSnapshotRepository.save(
                RankSnapshot.soloRank(player, tier, division, lp, 10, 10, score, capturedAt));
    }

    private RankingResponse ranking() {
        return rankingService.getWeeklyRanking(member.getId(), leagueId);
    }

    private static RankingEntryResponse entryOf(RankingResponse response, Player player) {
        return response.rankings().stream()
                .filter(entry -> entry.playerId().equals(player.getId()))
                .findFirst()
                .orElseThrow();
    }

    // ===== 주 시작 =====

    @Test
    @DisplayName("주 시작은 이번 주 월요일 00:00이다 (월요일 00:00 정각은 그 주, 일요일 밤은 지난주)")
    void weekStart() {
        assertThat(RankingService.weekStart(NOW)).isEqualTo(WEEK_START);
        assertThat(RankingService.weekStart(WEEK_START)).isEqualTo(WEEK_START);
        assertThat(RankingService.weekStart(LocalDateTime.of(2026, 11, 29, 23, 59, 59))).isEqualTo(WEEK_START);
        assertThat(RankingService.weekStart(LAST_SUNDAY)).isEqualTo(LocalDateTime.of(2026, 11, 16, 0, 0));
        assertThat(ranking().weekStart()).isEqualTo(WEEK_START);
    }

    // ===== 상승량 =====

    @Test
    @DisplayName("상승량은 가장 최근 기록 − 주 시작 직전의 마지막 기록이다 (지난주 앞 기록, 이번 주 중간 기록은 쓰지 않는다)")
    void weeklyDelta_fromLastSnapshotBeforeWeekStart() {
        Player faker = addPlayer(leagueId, "Faker");
        snapshot(faker, Tier.GOLD, Division.III, 10, LAST_SATURDAY);      // 1310: 지난주 앞 기록
        snapshot(faker, Tier.GOLD, Division.II, 50, LAST_SUNDAY);         // 1450: baseline
        snapshot(faker, Tier.GOLD, Division.II, 90, TUESDAY);             // 1490: 이번 주 중간
        snapshot(faker, Tier.GOLD, Division.I, 20, WEDNESDAY);            // 1520: current

        RankingEntryResponse entry = entryOf(ranking(), faker);

        assertThat(entry.status()).isEqualTo(RankingStatus.RANKED);
        assertThat(entry.rank()).isEqualTo(1);
        assertThat(entry.score()).isEqualTo(1520);
        assertThat(entry.weeklyDelta()).isEqualTo(70);
        assertThat(entry.tierDisplay()).isEqualTo("골드 1 20LP");
        assertThat(entry.tier()).isEqualTo(Tier.GOLD);
        assertThat(entry.division()).isEqualTo(Division.I);
        assertThat(entry.lp()).isEqualTo(20);
        assertThat(entry.riotId()).isEqualTo("Faker#KR1");
    }

    @Test
    @DisplayName("이번 주에 바뀐 게 없으면(지난주 기록만 있음) 상승량 0, 떨어졌으면 음수")
    void weeklyDelta_zeroAndNegative() {
        Player stay = addPlayer(leagueId, "Stay");
        snapshot(stay, Tier.SILVER, Division.I, 50, LAST_SUNDAY);
        Player drop = addPlayer(leagueId, "Drop");
        snapshot(drop, Tier.PLATINUM, Division.IV, 0, LAST_SUNDAY);       // 1600
        snapshot(drop, Tier.GOLD, Division.I, 75, TUESDAY);               // 1575

        RankingResponse response = ranking();

        assertThat(entryOf(response, stay).weeklyDelta()).isZero();
        assertThat(entryOf(response, drop).weeklyDelta()).isEqualTo(-25);
    }

    @Test
    @DisplayName("주 중간 등록자: 주 시작 이전 기록이 없으면 이번 주 첫 기록이 기준이다")
    void midWeekRegistrant_baselineIsFirstSnapshotThisWeek() {
        Player newbie = addPlayer(leagueId, "Newbie");
        snapshot(newbie, Tier.SILVER, Division.II, 0, TUESDAY);           // 1000: baseline
        snapshot(newbie, Tier.SILVER, Division.I, 0, WEDNESDAY);          // 1100: current
        Player once = addPlayer(leagueId, "Once");
        snapshot(once, Tier.BRONZE, Division.I, 40, TUESDAY);             // 기록 하나뿐

        RankingResponse response = ranking();

        assertThat(entryOf(response, newbie).weeklyDelta()).isEqualTo(100);
        assertThat(entryOf(response, once).weeklyDelta()).isZero();
        assertThat(entryOf(response, once).status()).isEqualTo(RankingStatus.RANKED);
    }

    @Test
    @DisplayName("월요일 00:00 정각 기록은 이번 주 기록이다 (기준은 그 이전 기록)")
    void snapshotExactlyAtWeekStart_belongsToThisWeek() {
        Player faker = addPlayer(leagueId, "Faker");
        snapshot(faker, Tier.GOLD, Division.II, 50, LAST_SUNDAY);         // 1450
        snapshot(faker, Tier.GOLD, Division.II, 80, WEEK_START);          // 1480

        assertThat(entryOf(ranking(), faker).weeklyDelta()).isEqualTo(30);
    }

    @Test
    @DisplayName("마스터 이상은 디비전 없이 표시한다")
    void apexTier_display() {
        Player master = addPlayer(leagueId, "Master");
        snapshot(master, Tier.MASTER, null, 120, TUESDAY);

        RankingEntryResponse entry = entryOf(ranking(), master);

        assertThat(entry.tierDisplay()).isEqualTo("마스터 120LP");
        assertThat(entry.division()).isNull();
        assertThat(entry.score()).isEqualTo(2920);
    }

    // ===== 배치 전 =====

    @Test
    @DisplayName("배치 전 플레이어(수집했는데 기록 없음)는 UNRANKED로 순위 없이 맨 뒤에 둔다")
    void noSnapshot_unrankedAtEnd() {
        Player unranked = addPlayer(leagueId, "Aaa");                     // 이름은 가장 앞이지만 맨 뒤로 간다
        unranked.markFetched(TUESDAY, false);                             // 수집했는데 솔로랭크 없음
        Player ranked = addPlayer(leagueId, "Zzz");
        snapshot(ranked, Tier.IRON, Division.IV, 0, TUESDAY);

        RankingResponse response = ranking();

        assertThat(response.rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(ranked.getId(), unranked.getId());
        RankingEntryResponse entry = entryOf(response, unranked);
        assertThat(entry.status()).isEqualTo(RankingStatus.UNRANKED);
        assertThat(entry.tierDisplay()).isEqualTo("배치 전");
        assertThat(entry.rank()).isNull();
        assertThat(entry.tier()).isNull();
        assertThat(entry.division()).isNull();
        assertThat(entry.lp()).isNull();
        assertThat(entry.score()).isNull();
        assertThat(entry.weeklyDelta()).isNull();
    }

    @Test
    @DisplayName("지난 기록이 있어도 마지막 수집에서 솔로랭크가 없었으면(시즌 초기화 후 배치 중) UNRANKED")
    void currentlyUnranked_evenWithOldSnapshots() {
        Player placing = addPlayer(leagueId, "Placing");
        snapshot(placing, Tier.DIAMOND, Division.I, 50, LAST_SUNDAY);
        placing.markFetched(TUESDAY, false);
        Player ranked = addPlayer(leagueId, "Ranked");
        snapshot(ranked, Tier.GOLD, Division.IV, 0, LAST_SUNDAY);
        ranked.markFetched(TUESDAY, true);

        RankingResponse response = ranking();

        assertThat(entryOf(response, placing).status()).isEqualTo(RankingStatus.UNRANKED);
        assertThat(entryOf(response, placing).tierDisplay()).isEqualTo("배치 전");
        assertThat(entryOf(response, ranked).rank()).isEqualTo(1);
    }

    @Test
    @DisplayName("등록하고 아직 한 번도 수집되지 않았으면 PENDING(\"수집 중…\"), 수집했는데 기록이 없으면 UNRANKED(\"배치 전\")")
    void neverFetched_pending() {
        Player fresh = addPlayer(leagueId, "Fresh");                      // 막 등록, lastFetchedAt 없음
        Player placement = addPlayer(leagueId, "Placement");
        placement.markFetched(TUESDAY, false);                            // 수집했는데 솔로랭크 없음
        Player ranked = addPlayer(leagueId, "Ranked");
        snapshot(ranked, Tier.GOLD, Division.IV, 0, TUESDAY);

        RankingResponse response = ranking();

        RankingEntryResponse pending = entryOf(response, fresh);
        assertThat(pending.status()).isEqualTo(RankingStatus.PENDING);
        assertThat(pending.tierDisplay()).isEqualTo("수집 중…");
        assertThat(pending.rank()).isNull();
        assertThat(pending.weeklyDelta()).isNull();
        assertThat(entryOf(response, placement).status()).isEqualTo(RankingStatus.UNRANKED);
        assertThat(entryOf(response, placement).tierDisplay()).isEqualTo("배치 전");
        // 순위 있는 사람 다음에, PENDING과 UNRANKED는 함께 이름순
        assertThat(response.rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(ranked.getId(), fresh.getId(), placement.getId());
    }

    @Test
    @DisplayName("기록이 있으면 수집 시각이 비어 있어도 PENDING이 아니다 (T3-1 전 데이터 등)")
    void hasSnapshot_notPendingEvenWithoutFetchTime() {
        Player old = addPlayer(leagueId, "Old");
        snapshot(old, Tier.SILVER, Division.I, 0, TUESDAY);

        assertThat(entryOf(ranking(), old).status()).isEqualTo(RankingStatus.RANKED);
    }

    @Test
    @DisplayName("순위 없는 사람(UNRANKED·PENDING)끼리는 이름순 (한글·영문 대소문자 구분 없이)")
    void unranked_sortedByName() {
        Player hangul = addPlayer(leagueId, "가나다");
        Player lower = addPlayer(leagueId, "banana");
        Player upper = addPlayer(leagueId, "Apple");

        assertThat(ranking().rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(upper.getId(), lower.getId(), hangul.getId());
    }

    // ===== 정렬 =====

    @Test
    @DisplayName("정렬: 상승량 내림차순 → 같으면 현재 점수 내림차순 → 같으면 이름순. 동점도 순위는 1, 2, 3, 4로 이어진다")
    void sortOrder() {
        Player bigGain = addPlayer(leagueId, "BigGain");
        snapshot(bigGain, Tier.IRON, Division.IV, 0, LAST_SUNDAY);        // 0
        snapshot(bigGain, Tier.IRON, Division.II, 0, TUESDAY);            // 200: +200
        Player highScore = addPlayer(leagueId, "HighScore");
        snapshot(highScore, Tier.DIAMOND, Division.I, 0, LAST_SUNDAY);    // 2700
        snapshot(highScore, Tier.DIAMOND, Division.I, 50, TUESDAY);       // 2750: +50
        Player sameB = addPlayer(leagueId, "bbb");
        snapshot(sameB, Tier.GOLD, Division.IV, 0, LAST_SUNDAY);          // 1200
        snapshot(sameB, Tier.GOLD, Division.IV, 50, TUESDAY);             // 1250: +50
        Player sameA = addPlayer(leagueId, "AAA");
        snapshot(sameA, Tier.GOLD, Division.IV, 0, LAST_SUNDAY);
        snapshot(sameA, Tier.GOLD, Division.IV, 50, WEDNESDAY);           // 1250: +50 (bbb와 완전히 같음)

        RankingResponse response = ranking();

        assertThat(response.rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(bigGain.getId(), highScore.getId(), sameA.getId(), sameB.getId());
        assertThat(response.rankings()).extracting(RankingEntryResponse::rank)
                .containsExactly(1, 2, 3, 4);
    }

    // ===== 티어 랭킹 (T4-4) =====

    @Test
    @DisplayName("티어 랭킹 리그: 현재 점수 내림차순 → 같으면 이름순. 상승량은 정렬에 안 쓰지만 응답에는 그대로, 배치 전은 맨 뒤")
    void tierMode_sortedByCurrentScore() {
        Player bigGain = addPlayer(leagueId, "BigGain");
        snapshot(bigGain, Tier.IRON, Division.IV, 0, LAST_SUNDAY);        // 0
        snapshot(bigGain, Tier.IRON, Division.II, 0, TUESDAY);            // 200: +200
        Player highScore = addPlayer(leagueId, "HighScore");
        snapshot(highScore, Tier.DIAMOND, Division.I, 0, LAST_SUNDAY);    // 2700
        snapshot(highScore, Tier.DIAMOND, Division.I, 50, TUESDAY);       // 2750: +50
        Player sameB = addPlayer(leagueId, "bbb");
        snapshot(sameB, Tier.GOLD, Division.IV, 50, TUESDAY);             // 1250
        Player sameA = addPlayer(leagueId, "AAA");
        snapshot(sameA, Tier.GOLD, Division.IV, 50, WEDNESDAY);           // 1250 (bbb와 점수 같음)
        Player placement = addPlayer(leagueId, "Placement");
        placement.markFetched(TUESDAY, false);                            // 수집했는데 솔로랭크 없음
        leagueService.updateSettings(owner.getId(), leagueId,
                new LeagueSettingsRequest("우리 리그", RankingMode.TIER, LeagueVisibility.PRIVATE));

        RankingResponse response = ranking();

        assertThat(response.rankingMode()).isEqualTo(RankingMode.TIER);
        assertThat(response.rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(highScore.getId(), sameA.getId(), sameB.getId(), bigGain.getId(), placement.getId());
        assertThat(response.rankings()).extracting(RankingEntryResponse::rank)
                .containsExactly(1, 2, 3, 4, null);
        assertThat(entryOf(response, bigGain).weeklyDelta()).isEqualTo(200);
    }

    @Test
    @DisplayName("랭킹 방식을 바꿔도 기록은 그대로이고 정렬만 바뀐다 (주간 상승량 ↔ 티어)")
    void switchingMode_onlyChangesOrder() {
        Player bigGain = addPlayer(leagueId, "BigGain");
        snapshot(bigGain, Tier.IRON, Division.IV, 0, LAST_SUNDAY);
        snapshot(bigGain, Tier.IRON, Division.II, 0, TUESDAY);            // 200: +200
        Player highScore = addPlayer(leagueId, "HighScore");
        snapshot(highScore, Tier.DIAMOND, Division.I, 0, LAST_SUNDAY);
        snapshot(highScore, Tier.DIAMOND, Division.I, 50, TUESDAY);       // 2750: +50

        assertThat(ranking().rankingMode()).isEqualTo(RankingMode.WEEKLY_GAIN);
        assertThat(ranking().rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(bigGain.getId(), highScore.getId());

        leagueService.updateSettings(owner.getId(), leagueId,
                new LeagueSettingsRequest("우리 리그", RankingMode.TIER, LeagueVisibility.PRIVATE));
        assertThat(ranking().rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(highScore.getId(), bigGain.getId());
        assertThat(ranking().rankings()).extracting(RankingEntryResponse::weeklyDelta).containsExactly(50, 200);

        leagueService.updateSettings(owner.getId(), leagueId,
                new LeagueSettingsRequest("우리 리그", RankingMode.WEEKLY_GAIN, LeagueVisibility.PRIVATE));
        assertThat(ranking().rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(bigGain.getId(), highScore.getId());
    }

    // ===== 그 밖의 값 =====

    @Test
    @DisplayName("updatedAt은 리그 플레이어 중 가장 최근 수집 시각이다")
    void updatedAt_latestFetchedAt() {
        addPlayer(leagueId, "One").markFetched(TUESDAY, true);
        addPlayer(leagueId, "Two").markFetched(WEDNESDAY, false);
        addPlayer(leagueId, "Three");                                     // 아직 수집 전

        assertThat(ranking().updatedAt()).isEqualTo(WEDNESDAY);
    }

    @Test
    @DisplayName("아무도 수집되지 않았으면 updatedAt은 null, 플레이어가 없으면 rankings는 빈 목록")
    void emptyValues() {
        RankingResponse empty = ranking();
        assertThat(empty.rankings()).isEmpty();
        assertThat(empty.updatedAt()).isNull();
        assertThat(empty.weekStart()).isEqualTo(WEEK_START);

        addPlayer(leagueId, "NotFetched");
        assertThat(ranking().updatedAt()).isNull();
    }

    @Test
    @DisplayName("다른 리그에만 등록된 플레이어는 나오지 않는다 (같은 플레이어가 두 리그에 있으면 양쪽 모두 나온다)")
    void onlyThisLeaguePlayers() {
        Long otherLeagueId = createLeague(owner, "다른 리그");
        Player other = addPlayer(otherLeagueId, "Other");
        snapshot(other, Tier.GOLD, Division.I, 0, TUESDAY);
        Player both = addPlayer(leagueId, "Both");
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(otherLeagueId).orElseThrow(), both, owner));
        snapshot(both, Tier.SILVER, Division.I, 0, TUESDAY);

        assertThat(ranking().rankings()).extracting(RankingEntryResponse::playerId)
                .containsExactly(both.getId());
        assertThat(rankingService.getWeeklyRanking(owner.getId(), otherLeagueId).rankings())
                .extracting(RankingEntryResponse::playerId)
                .containsExactlyInAnyOrder(other.getId(), both.getId());
    }

    // ===== 등록한 사람 (T4-3) =====

    @Test
    @DisplayName("줄마다 그 플레이어를 이 리그에 등록한 회원의 닉네임이 나온다 (순위 있는 사람·배치 전·수집 중 모두)")
    void addedByNickname_perRow() {
        Player byOwner = addPlayer(leagueId, "리그장이등록");
        snapshot(byOwner, Tier.GOLD, Division.II, 10, WEEK_START.minusDays(1));
        Player byMember = playerRepository.save(Player.create("puuid-멤버가등록", "멤버가등록", "KR1"));
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(leagueId).orElseThrow(), byMember, member));

        RankingResponse response = ranking();

        assertThat(entryOf(response, byOwner).addedByNickname()).isEqualTo("리그장");
        assertThat(entryOf(response, byMember).status()).isEqualTo(RankingStatus.PENDING);
        assertThat(entryOf(response, byMember).addedByNickname()).isEqualTo("멤버");
    }

    @Test
    @DisplayName("같은 플레이어가 두 리그에 있으면, 각 리그에서 그 리그에 등록한 사람이 나온다")
    void addedByNickname_isPerLeague() {
        Player both = addPlayer(leagueId, "두리그");
        Long otherLeagueId = createLeague(member, "다른 리그");
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(otherLeagueId).orElseThrow(), both, member));

        assertThat(entryOf(ranking(), both).addedByNickname()).isEqualTo("리그장");
        assertThat(entryOf(rankingService.getWeeklyRanking(member.getId(), otherLeagueId), both).addedByNickname())
                .isEqualTo("멤버");
    }

    // ===== 권한 =====

    @Test
    @DisplayName("리그장도 볼 수 있다")
    void owner_canView() {
        assertThat(rankingService.getWeeklyRanking(owner.getId(), leagueId).rankings()).isEqualTo(List.of());
    }

    @Test
    @DisplayName("리그 멤버가 아니면 403 NOT_LEAGUE_MEMBER")
    void outsider_forbidden() {
        assertThatThrownBy(() -> rankingService.getWeeklyRanking(outsider.getId(), leagueId))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
    }

    @Test
    @DisplayName("없는 리그면 404 LEAGUE_NOT_FOUND")
    void unknownLeague_notFound() {
        assertThatThrownBy(() -> rankingService.getWeeklyRanking(member.getId(), leagueId + 999))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);
    }
}
