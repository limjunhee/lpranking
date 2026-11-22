package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.entity.QueueType;
import io.github.limjunhee.lpranking.player.entity.RankSnapshot;
import io.github.limjunhee.lpranking.player.entity.Tier;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.player.repository.RankSnapshotRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotLeagueEntryResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;

/**
 * 플레이어 한 명 수집 테스트 (명세 §7.3). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * 실제 Riot API는 부르지 않는다. @MockitoBean으로 RiotApiClient를 가짜로 바꿔 "이번에 Riot이 돌려줄 랭크"를 정한다.
 */
@SpringBootTest
@Transactional
class RankCollectServiceTest {

    private static final String PUUID = "puuid-faker";
    private static final String SOLO = "RANKED_SOLO_5x5";
    private static final String FLEX = "RANKED_FLEX_SR";

    @Autowired
    private RankCollectService rankCollectService;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private RankSnapshotRepository rankSnapshotRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private Long playerId;

    @BeforeEach
    void setUp() {
        playerId = playerRepository.save(Player.create(PUUID, "Hide on bush", "KR1")).getId();
    }

    /** 이번 수집에서 Riot이 돌려줄 랭크 항목들을 정한다 */
    private void givenRiotEntries(RiotLeagueEntryResponse... entries) {
        given(riotApiClient.getLeagueEntriesByPuuid(eq(PUUID), any())).willReturn(List.of(entries));
    }

    private static RiotLeagueEntryResponse entry(String queueType, String tier, String rank, int lp, int wins, int losses) {
        return new RiotLeagueEntryResponse(queueType, tier, rank, lp, wins, losses);
    }

    private RankSnapshot latestSnapshot() {
        return rankSnapshotRepository.findFirstByPlayerIdOrderByCapturedAtDescIdDesc(playerId).orElseThrow();
    }

    private Player player() {
        return playerRepository.findById(playerId).orElseThrow();
    }

    // ===== 저장 =====

    @Test
    @DisplayName("처음 수집하면 솔로랭크 스냅샷을 저장하고, 점수를 계산해 넣고, lastFetchedAt을 남긴다")
    void firstCollect_saves() {
        // 자유랭크 항목이 섞여 와도 솔로랭크만 쓴다
        givenRiotEntries(entry(FLEX, "DIAMOND", "I", 90, 30, 10), entry(SOLO, "GOLD", "II", 50, 20, 15));
        LocalDateTime before = LocalDateTime.now();

        RankCollectResult result = rankCollectService.collect(playerId);

        assertThat(result).isEqualTo(RankCollectResult.SAVED);
        RankSnapshot snapshot = latestSnapshot();
        assertThat(snapshot.getQueueType()).isEqualTo(QueueType.RANKED_SOLO_5x5);
        assertThat(snapshot.getTier()).isEqualTo(Tier.GOLD);
        assertThat(snapshot.getDivision()).isEqualTo(Division.II);
        assertThat(snapshot.getLp()).isEqualTo(50);
        assertThat(snapshot.getWins()).isEqualTo(20);
        assertThat(snapshot.getLosses()).isEqualTo(15);
        assertThat(snapshot.getScore()).isEqualTo(1450);
        assertThat(snapshot.getCapturedAt()).isAfterOrEqualTo(before);
        assertThat(player().getLastFetchedAt()).isEqualTo(snapshot.getCapturedAt());

        // 사용자가 기다리지 않는 작업이라 BACKGROUND 정책으로 부른다
        verify(riotApiClient).getLeagueEntriesByPuuid(PUUID, RiotRetryPolicy.BACKGROUND);
    }

    @Test
    @DisplayName("값이 같으면 저장하지 않는다(UNCHANGED). 그래도 lastFetchedAt은 갱신한다 (T2-2 완료 조건)")
    void sameValues_notSaved() {
        givenRiotEntries(entry(SOLO, "GOLD", "II", 50, 20, 15));
        rankCollectService.collect(playerId);
        LocalDateTime firstFetchedAt = player().getLastFetchedAt();

        RankCollectResult result = rankCollectService.collect(playerId);

        assertThat(result).isEqualTo(RankCollectResult.UNCHANGED);
        assertThat(rankSnapshotRepository.count()).isEqualTo(1);
        assertThat(player().getLastFetchedAt()).isAfterOrEqualTo(firstFetchedAt);
    }

    @Test
    @DisplayName("티어·디비전·LP·승·패 중 하나라도 바뀌면 새 스냅샷을 저장한다")
    void anyChange_saved() {
        givenRiotEntries(entry(SOLO, "GOLD", "II", 50, 20, 15));
        rankCollectService.collect(playerId);

        // LP는 같고 승·패만 바뀐 경우 (이기고 지는 사이 LP가 같아질 수 있음)도 저장한다
        givenRiotEntries(entry(SOLO, "GOLD", "II", 50, 21, 16));
        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.SAVED);

        givenRiotEntries(entry(SOLO, "PLATINUM", "IV", 0, 22, 16));
        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.SAVED);

        assertThat(rankSnapshotRepository.count()).isEqualTo(3);
        RankSnapshot latest = latestSnapshot();
        assertThat(latest.getTier()).isEqualTo(Tier.PLATINUM);
        assertThat(latest.getScore()).isEqualTo(1600);
    }

    // ===== 배치 전 =====

    @Test
    @DisplayName("솔로랭크 기록이 없으면(배치 전, 자유랭크만 있음) 저장하지 않고 UNRANKED. lastFetchedAt은 갱신한다")
    void noSoloRank_unranked() {
        givenRiotEntries(entry(FLEX, "GOLD", "II", 50, 20, 15));

        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.UNRANKED);
        assertThat(rankSnapshotRepository.count()).isZero();
        assertThat(player().getLastFetchedAt()).isNotNull();

        givenRiotEntries();
        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.UNRANKED);
    }

    @Test
    @DisplayName("솔로랭크가 있었는지를 남긴다: 시즌 초기화로 배치 중이 되면 '지금 배치 중', 다시 랭크가 나오면 해제 (T3-1)")
    void soloRanked_tracksCurrentState() {
        assertThat(player().getSoloRanked()).isNull(); // 아직 확인 전
        assertThat(player().isCurrentlyUnranked()).isFalse();

        givenRiotEntries(entry(SOLO, "GOLD", "II", 50, 20, 15));
        rankCollectService.collect(playerId);
        assertThat(player().isCurrentlyUnranked()).isFalse();

        // 시즌 초기화: 솔로랭크 항목이 사라진다. 지난 시즌 스냅샷은 그대로 남는다
        givenRiotEntries();
        rankCollectService.collect(playerId);
        assertThat(player().isCurrentlyUnranked()).isTrue();
        assertThat(rankSnapshotRepository.count()).isEqualTo(1);

        // 같은 값이 다시 나와도(UNCHANGED) 랭크가 있으므로 해제한다
        givenRiotEntries(entry(SOLO, "GOLD", "II", 50, 20, 15));
        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.UNCHANGED);
        assertThat(player().isCurrentlyUnranked()).isFalse();
    }

    // ===== 마스터 이상 =====

    @Test
    @DisplayName("마스터 이상은 Riot이 디비전 \"I\"를 줘도 null로 저장하고, 같은 값이면 다시 저장하지 않는다")
    void apexTier_divisionNull() {
        givenRiotEntries(entry(SOLO, "MASTER", "I", 120, 100, 80));

        rankCollectService.collect(playerId);
        RankSnapshot snapshot = latestSnapshot();
        assertThat(snapshot.getTier()).isEqualTo(Tier.MASTER);
        assertThat(snapshot.getDivision()).isNull();
        assertThat(snapshot.getScore()).isEqualTo(2920);

        assertThat(rankCollectService.collect(playerId)).isEqualTo(RankCollectResult.UNCHANGED);
    }

    // ===== 실패 =====

    @Test
    @DisplayName("Riot이 모르는 티어·디비전 값을 주면 예외로 끝나고, 아무것도 저장하지 않는다(lastFetchedAt도 그대로)")
    void unknownValue_fails() {
        givenRiotEntries(entry(SOLO, "SUPERSTAR", "I", 50, 20, 15));
        assertThatThrownBy(() -> rankCollectService.collect(playerId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SUPERSTAR");

        givenRiotEntries(entry(SOLO, "GOLD", "V", 50, 20, 15));
        assertThatThrownBy(() -> rankCollectService.collect(playerId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("V");

        assertThat(rankSnapshotRepository.count()).isZero();
        assertThat(player().getLastFetchedAt()).isNull();
    }

    @Test
    @DisplayName("Riot 호출이 실패하면 예외가 그대로 나가고, 아무것도 저장하지 않는다(lastFetchedAt도 그대로)")
    void riotFailure_fails() {
        given(riotApiClient.getLeagueEntriesByPuuid(eq(PUUID), any()))
                .willThrow(new RiotApiException(ErrorCode.RIOT_API_ERROR));

        assertThatThrownBy(() -> rankCollectService.collect(playerId))
                .isInstanceOf(RiotApiException.class);
        assertThat(rankSnapshotRepository.count()).isZero();
        assertThat(player().getLastFetchedAt()).isNull();
    }

    @Test
    @DisplayName("없는 플레이어면 Riot을 부르지 않고 예외")
    void unknownPlayer_fails() {
        assertThatThrownBy(() -> rankCollectService.collect(Long.MAX_VALUE))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
