package io.github.limjunhee.lpranking.player.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.player.entity.RankSnapshot;

public interface RankSnapshotRepository extends JpaRepository<RankSnapshot, Long> {

    /**
     * 이 플레이어의 가장 최근 스냅샷 (수집할 때 비교 대상, 명세 §7.3).
     * 기록 시각이 같으면 나중에 저장한 것(id가 큰 것)을 고른다. INDEX(player_id, captured_at)를 탄다.
     */
    Optional<RankSnapshot> findFirstByPlayerIdOrderByCapturedAtDescIdDesc(Long playerId);

    // ===== 주간 랭킹 (명세 §7.2, T3-1) =====
    // 플레이어마다 따로 조회하면 20명일 때 최대 60번이 나간다. 리그 플레이어 전체를 한 번에 가져와서 쿼리 3번으로 끝낸다 (N+1 방지).
    // 각 쿼리는 "플레이어마다 조건에 맞는 시각(max/min)"을 서브쿼리로 구하고 그 시각의 스냅샷을 고른다.
    // 같은 플레이어에게 같은 시각의 기록이 둘 이상이면 여러 줄이 올 수 있어서, 서비스가 id로 하나를 고른다.

    /** 플레이어별 가장 최근 스냅샷 (current) */
    @Query("""
            select s from RankSnapshot s
            where s.player.id in :playerIds
              and s.capturedAt = (
                  select max(s2.capturedAt) from RankSnapshot s2
                  where s2.player = s.player)
            """)
    List<RankSnapshot> findLatestByPlayerIds(@Param("playerIds") Collection<Long> playerIds);

    /** 플레이어별로 기준 시각 이전(미포함)의 마지막 스냅샷 (baseline: 지난주 마지막 기록) */
    @Query("""
            select s from RankSnapshot s
            where s.player.id in :playerIds
              and s.capturedAt = (
                  select max(s2.capturedAt) from RankSnapshot s2
                  where s2.player = s.player and s2.capturedAt < :before)
            """)
    List<RankSnapshot> findLastBeforeByPlayerIds(
            @Param("playerIds") Collection<Long> playerIds, @Param("before") LocalDateTime before);

    /** 플레이어별로 기준 시각 이후(포함)의 첫 스냅샷 (baseline: 이번 주 중간에 처음 기록된 사람) */
    @Query("""
            select s from RankSnapshot s
            where s.player.id in :playerIds
              and s.capturedAt = (
                  select min(s2.capturedAt) from RankSnapshot s2
                  where s2.player = s.player and s2.capturedAt >= :from)
            """)
    List<RankSnapshot> findFirstFromByPlayerIds(
            @Param("playerIds") Collection<Long> playerIds, @Param("from") LocalDateTime from);

    // ===== 점수 이력 (명세 §8.4, T3-2) =====

    /** 이 플레이어의 기준 시각 이후(포함) 스냅샷, 시간순(같으면 id순). 그래프에 그대로 쓴다 */
    List<RankSnapshot> findAllByPlayerIdAndCapturedAtGreaterThanEqualOrderByCapturedAtAscIdAsc(
            Long playerId, LocalDateTime from);

    /** 이 플레이어의 기준 시각 이전(미포함) 마지막 스냅샷. 기간이 시작될 때의 점수(그래프 시작점) */
    Optional<RankSnapshot> findFirstByPlayerIdAndCapturedAtBeforeOrderByCapturedAtDescIdDesc(
            Long playerId, LocalDateTime before);
}
