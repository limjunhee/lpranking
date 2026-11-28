package io.github.limjunhee.lpranking.ranking.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.ranking.entity.WeeklyResultEntry;

/** 확정된 주 결과의 줄 (T4-13) */
public interface WeeklyResultEntryRepository extends JpaRepository<WeeklyResultEntry, Long> {

    /** 한 주의 순위표: 표 순서대로. 플레이어는 id만 쓰므로 join fetch하지 않는다(프록시 getId는 쿼리 없음) */
    @Query("select e from WeeklyResultEntry e where e.weeklyResult.id = :resultId order by e.position")
    List<WeeklyResultEntry> findAllByResultId(@Param("resultId") Long resultId);

    /** 리그를 지우기 전에 확정 기록의 줄을 먼저 지운다 (외래 키) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WeeklyResultEntry e where e.weeklyResult.id in "
            + "(select r.id from WeeklyResult r where r.league.id = :leagueId)")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
