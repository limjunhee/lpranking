package io.github.limjunhee.lpranking.ranking.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.service.LeagueAccessChecker;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.player.service.TierDisplay;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import lombok.RequiredArgsConstructor;

/**
 * 주간 랭킹 (명세 §7.2, §8.4): 이번 주에 점수(절대 점수, §7.1)를 얼마나 올렸는지로 순위를 매긴다.
 *
 * 플레이어마다
 * - current: 가장 최근 스냅샷
 * - baseline: 주 시작(이번 주 월요일 00:00) 이전의 마지막 스냅샷. 없으면 주 시작 이후 첫 스냅샷 (주 중간 등록자)
 * - weeklyDelta = current.score − baseline.score
 *
 * UNRANKED: 수집해 봤는데 스냅샷이 없거나(배치 전), 마지막 수집에서 솔로랭크가 없었던 사람 (시즌 초기화 후 배치 중 등. T3-1에서 명세에 추가)
 * PENDING: 스냅샷이 없고 아직 한 번도 수집되지 않은 사람 (막 등록함, "수집 중…")
 *
 * 정렬: weeklyDelta 내림차순 → current.score 내림차순 → Riot ID 이름순. UNRANKED·PENDING은 맨 뒤에 함께 이름순.
 * 동점이어도 같은 순위를 주지 않고 정렬 순서대로 1, 2, 3을 매긴다 (명세 §7.2 단순화).
 *
 * 쿼리 수는 플레이어 수와 관계없이 최대 6번이다: 리그 확인, 멤버 확인, 리그 플레이어(join fetch), 스냅샷 3번 (N+1 방지).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RankingService {

    /** 같은 시각 기록이 둘 이상이면 나중에 저장한 것(id가 큰 것)을 쓴다 (수집기의 "가장 최근 기록"과 같은 기준) */
    private static final BinaryOperator<RankSnapshot> LATER_SAVED = (a, b) -> a.getId() > b.getId() ? a : b;
    private static final BinaryOperator<RankSnapshot> EARLIER_SAVED = (a, b) -> a.getId() < b.getId() ? a : b;

    private final LeagueAccessChecker leagueAccessChecker;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final RankSnapshotRepository rankSnapshotRepository;
    private final Clock clock;

    public RankingResponse getWeeklyRanking(Long userId, Long leagueId) {
        // 리그 멤버, 또는 공개 리그면 누구나 볼 수 있다(T4-5). 없는 리그는 404, 그 밖에는 403 (명세 §8.4, §8.5)
        League league = leagueAccessChecker.requireViewable(userId, leagueId);
        RankingMode mode = league.getRankingMode();

        LocalDateTime weekStart = weekStart(LocalDateTime.now(clock));
        // 등록한 회원(addedBy)까지 한 번에 읽는다 (T4-3, 줄마다 닉네임을 보여 주므로 N+1 방지)
        List<LeaguePlayer> leaguePlayers = leaguePlayerRepository.findAllWithPlayerAndAddedByByLeagueId(leagueId);
        if (leaguePlayers.isEmpty()) {
            return new RankingResponse(mode, weekStart, null, List.of());
        }
        List<Player> players = leaguePlayers.stream().map(LeaguePlayer::getPlayer).toList();
        return new RankingResponse(mode, weekStart, latestFetchedAt(players), rank(mode, leaguePlayers, weekStart, null));
    }

    /**
     * 지난 주 순위표 (T4-13 주 결과 확정용): [weekStart, weekEnd) 구간을 이번 주 랭킹과 같은 규칙으로 계산한다.
     * - 마지막 점수 = weekEnd 이전의 마지막 기록, 기준 점수 = weekStart 이전의 마지막 기록(없으면 그 주의 첫 기록)
     * - weekEnd 이전에 기록이 하나도 없으면 "배치 전"(UNRANKED). 지금의 "솔로랭크 없음" 표시는 지난 주에 쓰지 않는다
     * - 어떤 플레이어를 넣을지는 부르는 쪽이 정한다(그 주가 끝나기 전에 등록된 플레이어). Riot은 부르지 않는다
     */
    public List<RankingEntryResponse> rankWeek(RankingMode mode, List<LeaguePlayer> leaguePlayers,
            LocalDateTime weekStart, LocalDateTime weekEnd) {
        if (leaguePlayers.isEmpty()) {
            return List.of();
        }
        return rank(mode, leaguePlayers, weekStart, Objects.requireNonNull(weekEnd));
    }

    /** weekEnd가 null이면 "지금"(이번 주 랭킹), 아니면 그 시각 직전까지의 기록으로 계산한다 */
    private List<RankingEntryResponse> rank(RankingMode mode, List<LeaguePlayer> leaguePlayers,
            LocalDateTime weekStart, LocalDateTime weekEnd) {
        boolean now = weekEnd == null;
        List<Player> players = leaguePlayers.stream()
                .map(LeaguePlayer::getPlayer)
                .toList();
        Map<Long, String> addedByNickname = leaguePlayers.stream()
                .collect(Collectors.toMap(lp -> lp.getPlayer().getId(), lp -> lp.getAddedBy().getNickname()));

        List<Long> playerIds = players.stream().map(Player::getId).toList();
        Map<Long, RankSnapshot> latest = byPlayerId(now
                ? rankSnapshotRepository.findLatestByPlayerIds(playerIds)
                : rankSnapshotRepository.findLastBeforeByPlayerIds(playerIds, weekEnd), LATER_SAVED);
        Map<Long, RankSnapshot> lastBefore = byPlayerId(
                rankSnapshotRepository.findLastBeforeByPlayerIds(playerIds, weekStart), LATER_SAVED);

        // 지난주 기록은 없고 기록은 있는 사람(이번 주 중간에 처음 수집된 사람)만 이번 주 첫 기록을 찾는다
        List<Long> newThisWeek = playerIds.stream()
                .filter(id -> latest.containsKey(id) && !lastBefore.containsKey(id))
                .toList();
        Map<Long, RankSnapshot> firstFrom = newThisWeek.isEmpty()
                ? Map.of()
                : byPlayerId(rankSnapshotRepository.findFirstFromByPlayerIds(newThisWeek, weekStart), EARLIER_SAVED);

        List<Row> ranked = new ArrayList<>();
        List<Row> unranked = new ArrayList<>();
        for (Player player : players) {
            RankSnapshot current = latest.get(player.getId());
            if (current == null || (now && player.isCurrentlyUnranked())) {
                RankingStatus status = now ? unrankedStatus(player, current) : RankingStatus.UNRANKED;
                unranked.add(new Row(player, addedByNickname.get(player.getId()), null, null, status));
                continue;
            }
            RankSnapshot baseline = lastBefore.containsKey(player.getId())
                    ? lastBefore.get(player.getId())
                    : firstFrom.getOrDefault(player.getId(), current);
            ranked.add(new Row(player, addedByNickname.get(player.getId()), current,
                    current.getScore() - baseline.getScore(), RankingStatus.RANKED));
        }

        ranked.sort(rankedOrder(mode));
        unranked.sort(Comparator.comparing(Row::player, Player.riotIdOrder()));

        List<RankingEntryResponse> rankings = new ArrayList<>(players.size());
        for (int i = 0; i < ranked.size(); i++) {
            rankings.add(toRankedEntry(i + 1, ranked.get(i)));
        }
        unranked.forEach(row -> rankings.add(toUnrankedEntry(row)));
        return rankings;
    }

    /**
     * 순위 있는 사람의 정렬 (리그의 랭킹 방식, T4-4).
     * - WEEKLY_GAIN: 이번 주 상승량 → 현재 점수 → Riot ID 이름순 (명세 §7.2)
     * - TIER: 현재 점수 → Riot ID 이름순. 상승량은 정렬에 쓰지 않지만 응답에는 그대로 담는다
     * 순위 없는 사람(배치 전·수집 중)은 어느 방식이든 맨 뒤에 이름순이다.
     */
    private static Comparator<Row> rankedOrder(RankingMode mode) {
        Comparator<Row> byScore = Comparator.comparing(row -> row.current().getScore(), Comparator.reverseOrder());
        Comparator<Row> byName = Comparator.comparing(Row::player, Player.riotIdOrder());
        if (mode == RankingMode.TIER) {
            return byScore.thenComparing(byName);
        }
        return Comparator.comparing(Row::weeklyDelta, Comparator.<Integer>reverseOrder())
                .thenComparing(byScore)
                .thenComparing(byName);
    }

    /** 주 시작: 이번 주 월요일 00:00 (명세 §7.2). 월요일 00:00 정각이면 그 시각이 주 시작이다 */
    public static LocalDateTime weekStart(LocalDateTime now) {
        return now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
    }

    private static Map<Long, RankSnapshot> byPlayerId(List<RankSnapshot> snapshots, BinaryOperator<RankSnapshot> pick) {
        return snapshots.stream()
                .collect(Collectors.toMap(snapshot -> snapshot.getPlayer().getId(), snapshot -> snapshot, pick));
    }

    /** updatedAt: 리그 플레이어 중 가장 최근 lastFetchedAt (명세 §8.4). 아무도 수집되지 않았으면 null */
    private static LocalDateTime latestFetchedAt(List<Player> players) {
        return players.stream()
                .map(Player::getLastFetchedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    private static RankingEntryResponse toRankedEntry(int rank, Row row) {
        RankSnapshot current = row.current();
        return new RankingEntryResponse(
                rank,
                row.player().getId(),
                row.player().getRiotId(),
                row.addedByNickname(),
                RankingStatus.RANKED,
                TierDisplay.of(current.getTier(), current.getDivision(), current.getLp()),
                current.getTier(),
                current.getDivision(),
                current.getLp(),
                current.getScore(),
                row.weeklyDelta());
    }

    /**
     * 순위 없는 사람의 상태: 기록이 없고 아직 한 번도 수집되지 않았으면 PENDING("수집 중…"), 그 밖에는 UNRANKED("배치 전").
     * 한 번이라도 수집되면 lastFetchedAt이 채워지므로(배치 전이어도, T2-2) 그때부터는 UNRANKED가 된다.
     */
    private static RankingStatus unrankedStatus(Player player, RankSnapshot current) {
        return current == null && player.getLastFetchedAt() == null ? RankingStatus.PENDING : RankingStatus.UNRANKED;
    }

    private static RankingEntryResponse toUnrankedEntry(Row row) {
        String tierDisplay = row.status() == RankingStatus.PENDING ? TierDisplay.PENDING : TierDisplay.UNRANKED;
        return new RankingEntryResponse(
                null, row.player().getId(), row.player().getRiotId(), row.addedByNickname(), row.status(), tierDisplay,
                null, null, null, null, null);
    }

    /** 정렬용 중간 값. UNRANKED·PENDING이면 current·weeklyDelta가 null */
    private record Row(Player player, String addedByNickname, RankSnapshot current, Integer weeklyDelta,
            RankingStatus status) {
    }
}
