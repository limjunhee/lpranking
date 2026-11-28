package io.github.limjunhee.lpranking.league.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.league.entity.LeagueBan;

/** 리그 차단 (T4-11) */
public interface LeagueBanRepository extends JpaRepository<LeagueBan, Long> {

    boolean existsByLeagueIdAndUserId(Long leagueId, Long userId);

    Optional<LeagueBan> findByLeagueIdAndUserId(Long leagueId, Long userId);

    /** 리그장에게 보여 줄 차단 목록: 닉네임까지 한 번에(N+1 방지), 먼저 차단한 순서 */
    @Query("select b from LeagueBan b join fetch b.user where b.league.id = :leagueId order by b.id")
    List<LeagueBan> findAllWithUserByLeagueId(@Param("leagueId") Long leagueId);

    /** 리그를 지우기 전에 차단 기록을 한 번에 지운다 (다른 deleteAllByLeagueId와 같은 이유로 flush·clear) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from LeagueBan b where b.league.id = :leagueId")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
