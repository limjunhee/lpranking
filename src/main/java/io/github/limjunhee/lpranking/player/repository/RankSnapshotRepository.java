package io.github.limjunhee.lpranking.player.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.limjunhee.lpranking.player.entity.RankSnapshot;

public interface RankSnapshotRepository extends JpaRepository<RankSnapshot, Long> {

    /**
     * 이 플레이어의 가장 최근 스냅샷 (수집할 때 비교 대상, 명세 §7.3).
     * 기록 시각이 같으면 나중에 저장한 것(id가 큰 것)을 고른다. INDEX(player_id, captured_at)를 탄다.
     */
    Optional<RankSnapshot> findFirstByPlayerIdOrderByCapturedAtDescIdDesc(Long playerId);
}
