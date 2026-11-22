package io.github.limjunhee.lpranking.collector;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.QueueType;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.player.service.ScoreCalculator;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotLeagueEntryResponse;

/**
 * 플레이어 한 명의 솔로랭크를 수집한다 (명세 §7.3). "언제·누구를" 수집할지는 스케줄러(T2-3)가 정한다.
 *
 * 순서: ① Riot으로 랭크 조회 → ② 솔로랭크만 골라 enum·점수로 변환 → ③ 트랜잭션 안에서
 *       lastFetchedAt 갱신 → 가장 최근 스냅샷과 비교 → 바뀌었을 때만 저장.
 *
 * - Riot 호출은 트랜잭션 밖에서 한다 (명세 §3). BACKGROUND 정책은 429에서 최대 2분 가까이 기다릴 수 있어서,
 *   그동안 DB 연결을 붙잡지 않게 저장 단계만 TransactionTemplate으로 묶는다. 플레이어마다 별도 트랜잭션이다.
 * - Riot 호출 실패, 모르는 티어·디비전 값은 예외로 끝나고 아무것도 저장하지 않는다(lastFetchedAt도 그대로).
 *   로그를 남기고 다음 플레이어로 넘어가는 것은 스케줄러가 맡는다 (§7.3).
 */
@Service
public class RankCollectService {

    private final PlayerRepository playerRepository;
    private final RankSnapshotRepository rankSnapshotRepository;
    private final RiotApiClient riotApiClient;
    private final ScoreCalculator scoreCalculator;
    private final TransactionTemplate transactionTemplate;

    public RankCollectService(
            PlayerRepository playerRepository,
            RankSnapshotRepository rankSnapshotRepository,
            RiotApiClient riotApiClient,
            ScoreCalculator scoreCalculator,
            PlatformTransactionManager transactionManager) {
        this.playerRepository = playerRepository;
        this.rankSnapshotRepository = rankSnapshotRepository;
        this.riotApiClient = riotApiClient;
        this.scoreCalculator = scoreCalculator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * @throws IllegalArgumentException 없는 플레이어, Riot이 모르는 티어·디비전 값을 줄 때
     * @throws io.github.limjunhee.lpranking.riot.exception.RiotApiException Riot 호출 실패 (재시도까지 실패)
     */
    public RankCollectResult collect(Long playerId) {
        String puuid = playerRepository.findById(playerId)
                .map(Player::getPuuid)
                .orElseThrow(() -> new IllegalArgumentException("플레이어가 없습니다: " + playerId));

        // ① 사용자가 기다리지 않는 작업이라 BACKGROUND(재시도 3회, 대기 상한 없음)
        List<RiotLeagueEntryResponse> entries = riotApiClient.getLeagueEntriesByPuuid(puuid, RiotRetryPolicy.BACKGROUND);

        // ② 솔로랭크만 쓴다. 저장 전에 변환·점수 계산을 끝내서, 값이 이상하면 아무것도 바꾸지 않고 실패한다
        Optional<SoloRank> soloRank = entries.stream()
                .filter(entry -> QueueType.RANKED_SOLO_5x5.name().equals(entry.queueType()))
                .findFirst()
                .map(this::toSoloRank);
        LocalDateTime now = LocalDateTime.now();

        // ③ 저장 단계만 트랜잭션
        return transactionTemplate.execute(status -> save(playerId, soloRank, now));
    }

    private RankCollectResult save(Long playerId, Optional<SoloRank> soloRank, LocalDateTime now) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new IllegalArgumentException("플레이어가 없습니다: " + playerId));
        // Riot 조회에 성공했으므로, 값이 그대로여도 배치 전이어도 "마지막으로 확인한 시각"을 갱신한다.
        // 솔로랭크가 있었는지도 같이 남긴다: 시즌 초기화로 배치 중이면 주간 랭킹에서 UNRANKED로 보여 준다 (T3-1)
        player.markFetched(now, soloRank.isPresent());

        if (soloRank.isEmpty()) {
            return RankCollectResult.UNRANKED;
        }
        SoloRank rank = soloRank.get();

        boolean unchanged = rankSnapshotRepository.findFirstByPlayerIdOrderByCapturedAtDescIdDesc(playerId)
                .map(latest -> latest.hasSameRank(rank.tier(), rank.division(), rank.lp(), rank.wins(), rank.losses()))
                .orElse(false); // 처음 수집이면 비교할 기록이 없으므로 무조건 저장
        if (unchanged) {
            return RankCollectResult.UNCHANGED;
        }

        rankSnapshotRepository.save(RankSnapshot.soloRank(player, rank.tier(), rank.division(),
                rank.lp(), rank.wins(), rank.losses(), rank.score(), now));
        return RankCollectResult.SAVED;
    }

    /**
     * Riot 문자열("GOLD", "II")을 enum으로 바꾸고 점수를 계산한다.
     * enum 이름이 Riot 값과 같아서 valueOf로 바꾼다. 모르는 값(새 티어 추가 등)이면 IllegalArgumentException.
     * 마스터 이상은 Riot이 rank로 "I"를 주지만 의미가 없으므로 버린다 (명세 §6.6).
     */
    private SoloRank toSoloRank(RiotLeagueEntryResponse entry) {
        Tier tier = parse(Tier.class, entry.tier(), "티어");
        Division division = tier.hasDivision() ? parse(Division.class, entry.rank(), "디비전") : null;
        int score = scoreCalculator.calculate(tier, division, entry.leaguePoints());
        return new SoloRank(tier, division, entry.leaguePoints(), entry.wins(), entry.losses(), score);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String label) {
        if (value == null) {
            throw new IllegalArgumentException("Riot 응답에 " + label + " 값이 없습니다.");
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Riot 응답의 " + label + " 값을 알 수 없습니다: " + value, e);
        }
    }

    /** Riot 응답을 변환한 솔로랭크 값 (이 클래스 안에서만 쓴다) */
    private record SoloRank(Tier tier, Division division, int lp, int wins, int losses, int score) {
    }
}
