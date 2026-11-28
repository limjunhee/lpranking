package io.github.limjunhee.lpranking.ranking.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.league.service.LeagueAccessChecker;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.BestRecord;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Champion;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Week;
import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse.Winner;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResultEntry;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultEntryRepository;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultRepository;
import lombok.RequiredArgsConstructor;

/**
 * 명예의 전당 (T4-14). 확정된 주 결과(T4-13)를 읽기만 한다(새로 저장하는 것 없음).
 *
 * 주간 1위 = 그 주 **상승량 1위** (사용자 결정)
 * - 그 주의 랭킹 방식과 관계없다(티어 랭킹 리그의 1위는 매주 같은 사람이 되기 쉬워서). 확정 기록에는 모든 줄의 상승량이 있다
 * - 가장 큰 상승량이 0 이하이면 그 주는 우승자 없음(아무도 오르지 않은 주를 우승으로 치지 않음)
 * - 같은 상승량이면 공동 우승: 모두 1회씩
 * - 배치 전(순위 없음) 줄은 보지 않는다
 *
 * 이름: 우승 횟수 순위는 같은 플레이어(player_id)를 묶어 **지금 Riot ID**로, 주별 기록은 **그 주에 확정된 Riot ID** 그대로.
 * 리그에서 지워진 플레이어도 지난 기록이므로 남는다.
 * 쿼리 수: 리그 확인, 확정된 주 목록, 순위 있는 줄(주·플레이어 join fetch) — 주·플레이어 수와 무관.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class HallOfFameService {

    private final LeagueAccessChecker leagueAccessChecker;
    private final WeeklyResultRepository weeklyResultRepository;
    private final WeeklyResultEntryRepository weeklyResultEntryRepository;

    /** 리그를 볼 수 있는 사람만(이번 주 랭킹과 같음). 기록이 없으면 빈 목록 */
    public HallOfFameResponse getHallOfFame(Long userId, Long leagueId) {
        leagueAccessChecker.requireViewable(userId, leagueId);
        List<LocalDateTime> weekStarts = weeklyResultRepository.findWeekStartsByLeagueId(leagueId);
        Map<LocalDateTime, List<WeeklyResultEntry>> byWeek = weeklyResultEntryRepository
                .findAllWithResultAndPlayerByLeagueIdAndStatus(leagueId, RankingStatus.RANKED).stream()
                .filter(entry -> entry.getWeeklyDelta() != null)
                .collect(Collectors.groupingBy(entry -> entry.getWeeklyResult().getWeekStart(),
                        LinkedHashMap::new, Collectors.toList()));

        List<Week> weeks = new ArrayList<>();
        Map<Long, ChampionTally> tallies = new LinkedHashMap<>();
        BestRecord best = null;
        for (int i = weekStarts.size() - 1; i >= 0; i--) {
            LocalDateTime weekStart = weekStarts.get(i);
            LocalDate start = weekStart.toLocalDate();
            List<WeeklyResultEntry> winners = winnersOf(byWeek.getOrDefault(weekStart, List.of()));
            weeks.add(new Week(start, start.plusDays(6), winners.stream()
                    .map(entry -> new Winner(entry.getPlayer().getId(), entry.getRiotId(), entry.getWeeklyDelta()))
                    .toList()));
            for (WeeklyResultEntry entry : winners) {
                tallies.computeIfAbsent(entry.getPlayer().getId(), id -> new ChampionTally(entry.getPlayer()))
                        .add(entry.getWeeklyDelta());
                // 같은 최고 기록이면 먼저 세운 주(더 오래된 주)를 남긴다: 최근 주부터 보므로 같거나 크면 바꾼다
                if (best == null || entry.getWeeklyDelta() >= best.weeklyDelta()) {
                    best = new BestRecord(start, start.plusDays(6), entry.getPlayer().getId(), entry.getRiotId(),
                            entry.getWeeklyDelta());
                }
            }
        }

        List<Champion> champions = tallies.values().stream()
                .map(tally -> new Champion(tally.player.getId(), tally.player.getRiotId(), tally.wins, tally.bestDelta))
                .sorted(Comparator.comparingInt(Champion::wins).reversed()
                        .thenComparing(Comparator.comparingInt(Champion::bestDelta).reversed())
                        .thenComparing(Champion::riotId, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new HallOfFameResponse(champions, best, weeks);
    }

    /** 한 주의 1위들: 가장 큰 상승량이 0보다 클 때만, 그 상승량인 줄 모두(공동 우승). 표 순서 그대로 */
    private static List<WeeklyResultEntry> winnersOf(List<WeeklyResultEntry> entries) {
        int top = entries.stream().mapToInt(WeeklyResultEntry::getWeeklyDelta).max().orElse(0);
        if (top <= 0) {
            return List.of();
        }
        return entries.stream().filter(entry -> entry.getWeeklyDelta() == top).toList();
    }

    /** 우승 횟수 세기용 */
    private static final class ChampionTally {
        private final Player player;
        private int wins;
        private int bestDelta;

        private ChampionTally(Player player) {
            this.player = player;
        }

        private void add(int delta) {
            wins++;
            bestDelta = Math.max(bestDelta, delta);
        }
    }
}
