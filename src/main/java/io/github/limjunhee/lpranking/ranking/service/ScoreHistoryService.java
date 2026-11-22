package io.github.limjunhee.lpranking.ranking.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.player.service.TierDisplay;
import io.github.limjunhee.lpranking.ranking.dto.ScoreHistoryPoint;
import io.github.limjunhee.lpranking.ranking.dto.ScoreHistoryResponse;
import lombok.RequiredArgsConstructor;

/**
 * 점수 이력 (명세 §8.4): 한 플레이어의 최근 days일 점수 변화를 시간순으로 돌려준다. 프론트의 이력 그래프(T3-7)가 쓴다.
 *
 * 기간: "지금"(Clock 빈) − days일부터 지금까지.
 * 시작점: 스냅샷은 랭크가 바뀔 때만 저장되므로, 기간 동안 게임을 안 한 사람은 기간 안 기록이 0개라 그래프가 빈다.
 * 그래서 기간 시작 직전의 마지막 기록을 "기간 시작 시각"의 점으로 맨 앞에 넣는다 (그 순간의 점수가 바로 그 값이라 사실과 같다).
 * 등록 전 기간은 기록 자체가 없어서 채울 수 없다 (Riot API는 현재 랭크만 준다).
 *
 * 지금 배치 중인 사람(UNRANKED)도 지난 기록이 있으면 그대로 보여 준다 ("과거에 어땠나"를 보는 기능).
 * 쿼리: 리그·멤버·등록 확인, 플레이어, 기간 안 기록, 시작 직전 기록. 기록은 바뀔 때만 쌓여 90일이어도 수백 개를 넘기 어렵다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ScoreHistoryService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 90;

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final RankSnapshotRepository rankSnapshotRepository;
    private final Clock clock;

    /**
     * @param days 1 ~ 90 (범위 검사는 컨트롤러가 한다. 벗어나면 400 INVALID_INPUT)
     */
    public ScoreHistoryResponse getHistory(Long userId, Long leagueId, Long playerId, int days) {
        // 없는 리그 404 → 멤버 아님 403 → 이 리그에 없는 플레이어 404 (명세 §8.4, §8.5)
        if (!leagueRepository.existsById(leagueId)) {
            throw new BusinessException(ErrorCode.LEAGUE_NOT_FOUND);
        }
        if (!leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }
        // 아예 없는 플레이어 id도 같은 404로 응답해서, 다른 리그의 플레이어 id가 있는지 드러나지 않게 한다
        Player player = leaguePlayerRepository.findByLeagueIdAndPlayerId(leagueId, playerId)
                .map(LeaguePlayer::getPlayer)
                .orElseThrow(() -> new BusinessException(ErrorCode.PLAYER_NOT_IN_LEAGUE));

        LocalDateTime from = LocalDateTime.now(clock).minusDays(days);
        List<RankSnapshot> inRange = rankSnapshotRepository
                .findAllByPlayerIdAndCapturedAtGreaterThanEqualOrderByCapturedAtAscIdAsc(playerId, from);

        List<ScoreHistoryPoint> history = new ArrayList<>(inRange.size() + 1);
        // 기간 시작 시각에 바로 기록이 있으면 그 기록이 시작점이므로 따로 넣지 않는다 (같은 시각에 점이 두 개 생기지 않게)
        boolean startsExactlyAtFrom = !inRange.isEmpty() && inRange.getFirst().getCapturedAt().equals(from);
        if (!startsExactlyAtFrom) {
            rankSnapshotRepository.findFirstByPlayerIdAndCapturedAtBeforeOrderByCapturedAtDescIdDesc(playerId, from)
                    .ifPresent(before -> history.add(toPoint(before, from)));
        }
        inRange.forEach(snapshot -> history.add(toPoint(snapshot, snapshot.getCapturedAt())));

        return new ScoreHistoryResponse(player.getId(), player.getRiotId(), history);
    }

    private static ScoreHistoryPoint toPoint(RankSnapshot snapshot, LocalDateTime at) {
        return new ScoreHistoryPoint(
                at,
                snapshot.getScore(),
                TierDisplay.of(snapshot.getTier(), snapshot.getDivision(), snapshot.getLp()));
    }
}
