package io.github.limjunhee.lpranking.ranking.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.ranking.entity.WeeklyResult;

/** 확정된 주 결과 (T4-13) */
public interface WeeklyResultRepository extends JpaRepository<WeeklyResult, Long> {

    boolean existsByLeagueIdAndWeekStart(Long leagueId, LocalDateTime weekStart);

    Optional<WeeklyResult> findByLeagueIdAndWeekStart(Long leagueId, LocalDateTime weekStart);

    /** 이 리그에서 확정된 주들(오래된 순). 빠진 주 찾기와 이전/다음 주 이동에 쓴다 */
    @Query("select r.weekStart from WeeklyResult r where r.league.id = :leagueId order by r.weekStart")
    List<LocalDateTime> findWeekStartsByLeagueId(@Param("leagueId") Long leagueId);

    /** 리그를 지우기 전에 확정 기록을 지운다 (줄은 WeeklyResultEntryRepository에서 먼저) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WeeklyResult r where r.league.id = :leagueId")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
