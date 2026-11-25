package io.github.limjunhee.lpranking.league.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;

public interface LeaguePlayerRepository extends JpaRepository<LeaguePlayer, Long> {

    /** 리그에 등록된 플레이어 수 (20명 제한 검사, 리그 상세) */
    long countByLeagueId(Long leagueId);

    /** 이 플레이어가 이 리그에 이미 등록돼 있는지 (중복 등록 확인) */
    boolean existsByLeagueIdAndPlayerId(Long leagueId, Long playerId);

    /** 등록 해제할 기록 찾기 */
    Optional<LeaguePlayer> findByLeagueIdAndPlayerId(Long leagueId, Long playerId);

    /**
     * 리그 상세의 플레이어 목록.
     * join fetch: 플레이어 정보(Riot ID)를 한 번에 가져와서, 목록을 돌며 플레이어마다 SELECT가 나가지 않게 한다(N+1 방지).
     * 정렬은 Riot ID 이름순이라 DB가 아니라 서비스에서 한다 (DB 정렬 규칙에 따라 결과가 달라지지 않게).
     */
    @Query("select lp from LeaguePlayer lp join fetch lp.player where lp.league.id = :leagueId")
    List<LeaguePlayer> findAllWithPlayerByLeagueId(@Param("leagueId") Long leagueId);

    /**
     * 주간 랭킹용 (T4-3): 플레이어와 "등록한 회원"(addedBy)까지 한 번에 가져온다.
     * 순위표 줄마다 등록한 사람 닉네임을 보여 주는데, 따로 읽으면 줄 수만큼 쿼리가 더 나간다(N+1).
     */
    @Query("select lp from LeaguePlayer lp join fetch lp.player join fetch lp.addedBy where lp.league.id = :leagueId")
    List<LeaguePlayer> findAllWithPlayerAndAddedByByLeagueId(@Param("leagueId") Long leagueId);

    /**
     * 수집 대상: 어떤 리그에든 등록된 플레이어 id를 중복 없이, id 순서로 (명세 §7.3).
     * 두 리그에 등록된 사람도 한 번만 수집하고, 모든 리그에서 해제된 플레이어는 수집하지 않는다.
     */
    @Query("select distinct lp.player.id from LeaguePlayer lp order by lp.player.id")
    List<Long> findDistinctPlayerIds();

    /** 여러 리그의 등록 플레이어 수를 한 번의 GROUP BY 쿼리로 센다 (내 리그 목록) */
    @Query("""
            select new io.github.limjunhee.lpranking.league.repository.LeaguePlayerCount(lp.league.id, count(lp))
            from LeaguePlayer lp
            where lp.league.id in :leagueIds
            group by lp.league.id
            """)
    List<LeaguePlayerCount> countPlayersByLeagueIds(@Param("leagueIds") Collection<Long> leagueIds);

    /**
     * 리그 삭제 전에 등록 플레이어 기록을 한 번에 지운다 (명세 §8.2). Player와 랭크 기록은 다른 리그에서 쓸 수 있어서 남긴다.
     * 일괄 DELETE라 영속성 컨텍스트와 DB가 어긋나지 않게 앞뒤로 flush·clear 한다 (LeagueUserRepository와 같은 이유).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from LeaguePlayer lp where lp.league.id = :leagueId")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
