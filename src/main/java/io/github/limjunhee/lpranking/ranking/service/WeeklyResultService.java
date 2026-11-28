package io.github.limjunhee.lpranking.ranking.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.service.LeagueAccessChecker;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.service.TierDisplay;
import io.github.limjunhee.lpranking.ranking.dto.RankingEntryResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingStatus;
import io.github.limjunhee.lpranking.ranking.dto.WeeklyResultResponse;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResult;
import io.github.limjunhee.lpranking.ranking.entity.WeeklyResultEntry;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultEntryRepository;
import io.github.limjunhee.lpranking.ranking.repository.WeeklyResultRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * 주 결과 확정과 지난 기록 (T4-13).
 *
 * 확정: 끝난 주(월 00:00 ~ 다음 월 00:00)의 순위표를 이번 주 랭킹과 같은 규칙(RankingService.rankWeek)으로 계산해 그대로 저장한다.
 * - 리그를 만든 주부터 지난주까지, 아직 확정되지 않은 주를 모두 채운다(서버가 꺼져 있던 주도 켤 때 채움, 사용자 결정)
 * - 그 주에 넣을 플레이어: 지금 리그에 있고 그 주가 끝나기 전에 등록된 플레이어(league_players.added_at).
 *   제때(월요일) 확정하면 그때 리그 그대로지만, 나중에 채우는 주는 그 사이 지워진 플레이어가 빠진다(알려진 한계)
 * - 한 주마다 따로 트랜잭션: 한 주가 실패해도 다른 주는 저장된다. 같은 주를 동시에 확정하면 UNIQUE가 하나만 남긴다
 * - Riot은 부르지 않는다(기록만 읽음)
 *
 * 조회: 리그를 볼 수 있는 사람(멤버, 공개 리그면 누구나)만. 날짜를 안 주면 가장 최근 확정된 주.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class WeeklyResultService {

    private final LeagueRepository leagueRepository;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final WeeklyResultRepository weeklyResultRepository;
    private final WeeklyResultEntryRepository weeklyResultEntryRepository;
    private final RankingService rankingService;
    private final LeagueAccessChecker leagueAccessChecker;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public WeeklyResultService(LeagueRepository leagueRepository, LeaguePlayerRepository leaguePlayerRepository,
            WeeklyResultRepository weeklyResultRepository, WeeklyResultEntryRepository weeklyResultEntryRepository,
            RankingService rankingService, LeagueAccessChecker leagueAccessChecker,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.leagueRepository = leagueRepository;
        this.leaguePlayerRepository = leaguePlayerRepository;
        this.weeklyResultRepository = weeklyResultRepository;
        this.weeklyResultEntryRepository = weeklyResultEntryRepository;
        this.rankingService = rankingService;
        this.leagueAccessChecker = leagueAccessChecker;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 모든 리그의 빠진 주를 확정한다 (매주 월요일 00:05, 서버가 켜질 때). 새로 확정한 주의 수를 돌려준다.
     * 이번 주(아직 안 끝난 주)는 확정하지 않는다.
     * SUPPORTS: 스케줄러에서는 바깥 트랜잭션 없이 돌아 주마다 따로 저장되고(한 주 실패가 다른 주를 되돌리지 않음),
     * 테스트처럼 바깥 트랜잭션이 있으면 그 안에서 돈다(클래스의 readOnly를 덮어써 저장할 수 있게)
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public int finalizeMissingWeeks() {
        LocalDateTime currentWeek = RankingService.weekStart(LocalDateTime.now(clock));
        int finalized = 0;
        for (League league : leagueRepository.findAll()) {
            Set<LocalDateTime> done = new HashSet<>(weeklyResultRepository.findWeekStartsByLeagueId(league.getId()));
            for (LocalDateTime week = RankingService.weekStart(league.getCreatedAt());
                    week.isBefore(currentWeek); week = week.plusWeeks(1)) {
                if (!done.contains(week) && finalizeWeek(league.getId(), week)) {
                    finalized++;
                }
            }
        }
        return finalized;
    }

    /** 한 리그의 한 주를 확정한다(자기 트랜잭션). 이미 확정됐거나 리그가 사라졌으면 false */
    boolean finalizeWeek(Long leagueId, LocalDateTime weekStart) {
        try {
            return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
                if (weeklyResultRepository.existsByLeagueIdAndWeekStart(leagueId, weekStart)) {
                    return false;
                }
                League league = leagueRepository.findById(leagueId).orElse(null);
                if (league == null) {
                    return false;
                }
                LocalDateTime weekEnd = weekStart.plusWeeks(1);
                List<LeaguePlayer> leaguePlayers = leaguePlayerRepository.findAllWithPlayerAndAddedByByLeagueId(leagueId)
                        .stream()
                        .filter(lp -> lp.getAddedAt().isBefore(weekEnd))
                        .toList();
                List<RankingEntryResponse> rankings =
                        rankingService.rankWeek(league.getRankingMode(), leaguePlayers, weekStart, weekEnd);

                WeeklyResult result = weeklyResultRepository.saveAndFlush(
                        WeeklyResult.of(league, weekStart, league.getRankingMode()));
                Map<Long, Player> players = leaguePlayers.stream()
                        .map(LeaguePlayer::getPlayer)
                        .collect(Collectors.toMap(Player::getId, Function.identity()));
                List<WeeklyResultEntry> entries = new ArrayList<>(rankings.size());
                for (int i = 0; i < rankings.size(); i++) {
                    RankingEntryResponse row = rankings.get(i);
                    entries.add(WeeklyResultEntry.of(result, i + 1, players.get(row.playerId()), row));
                }
                weeklyResultEntryRepository.saveAll(entries);
                log.info("주 결과 확정: 리그 {}, {} 주, {}줄", leagueId, weekStart.toLocalDate(), entries.size());
                return true;
            }));
        } catch (DataIntegrityViolationException e) {
            // 스케줄러와 서버 시작 채우기가 같은 주를 동시에 확정한 경우: UNIQUE(uk_weekly_results_league_week)가 하나만 남긴다
            log.info("주 결과가 이미 확정됨: 리그 {}, {} 주", leagueId, weekStart.toLocalDate());
            return false;
        }
    }

    /**
     * 지난 기록 조회. weekStart가 없으면 가장 최근 확정된 주. 월요일이 아닌 날짜를 주면 그 날짜가 든 주로 본다.
     * 볼 수 없는 리그 403/404(이번 주 랭킹과 같음), 확정된 주가 없거나 그 주가 없으면 404(WEEKLY_RESULT_NOT_FOUND).
     */
    public WeeklyResultResponse getResult(Long userId, Long leagueId, LocalDate weekStart) {
        leagueAccessChecker.requireViewable(userId, leagueId);
        List<LocalDateTime> weeks = weeklyResultRepository.findWeekStartsByLeagueId(leagueId);
        if (weeks.isEmpty()) {
            throw new BusinessException(ErrorCode.WEEKLY_RESULT_NOT_FOUND);
        }
        LocalDateTime target = weekStart == null
                ? weeks.get(weeks.size() - 1)
                : RankingService.weekStart(weekStart.atStartOfDay());
        WeeklyResult result = weeklyResultRepository.findByLeagueIdAndWeekStart(leagueId, target)
                .orElseThrow(() -> new BusinessException(ErrorCode.WEEKLY_RESULT_NOT_FOUND));

        List<RankingEntryResponse> rankings = weeklyResultEntryRepository.findAllByResultId(result.getId()).stream()
                .map(WeeklyResultService::toResponse)
                .toList();
        int index = weeks.indexOf(target);
        LocalDate previous = index > 0 ? weeks.get(index - 1).toLocalDate() : null;
        LocalDate next = index < weeks.size() - 1 ? weeks.get(index + 1).toLocalDate() : null;
        return new WeeklyResultResponse(target.toLocalDate(), target.toLocalDate().plusDays(6), result.getRankingMode(),
                result.getFinalizedAt(), rankings, previous, next);
    }

    /** 리그를 지우기 전에 확정 기록을 지운다 (줄 → 주 순서, 외래 키) */
    @Transactional
    public void deleteAllForLeague(Long leagueId) {
        weeklyResultEntryRepository.deleteAllByLeagueId(leagueId);
        weeklyResultRepository.deleteAllByLeagueId(leagueId);
    }

    private static RankingEntryResponse toResponse(WeeklyResultEntry entry) {
        String tierDisplay = entry.getStatus() == RankingStatus.RANKED
                ? TierDisplay.of(entry.getTier(), entry.getDivision(), entry.getLp())
                : TierDisplay.UNRANKED;
        return new RankingEntryResponse(entry.getRank(), entry.getPlayer().getId(), entry.getRiotId(),
                entry.getAddedByNickname(), entry.getStatus(), tierDisplay, entry.getTier(), entry.getDivision(),
                entry.getLp(), entry.getScore(), entry.getWeeklyDelta());
    }
}
