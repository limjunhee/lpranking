package io.github.limjunhee.lpranking.league.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.league.entity.JoinRequest;

/** 공개 리그 참가 신청 (T4-6) */
public interface JoinRequestRepository extends JpaRepository<JoinRequest, Long> {

    boolean existsByLeagueIdAndUserId(Long leagueId, Long userId);

    Optional<JoinRequest> findByLeagueIdAndUserId(Long leagueId, Long userId);

    /** 이 리그의 신청 하나 (다른 리그의 신청 id로 승인·거절하지 못하게 리그도 함께 확인) */
    Optional<JoinRequest> findByIdAndLeagueId(Long id, Long leagueId);

    /** 리그장에게 보여 줄 신청 목록: 신청자 닉네임까지 한 번에(N+1 방지), 먼저 신청한 순서 */
    @Query("select r from JoinRequest r join fetch r.user where r.league.id = :leagueId order by r.id")
    List<JoinRequest> findAllWithUserByLeagueId(@Param("leagueId") Long leagueId);

    /** 여러 리그의 대기 중인 신청 수 (내 리그 목록의 "참가 신청 N" 배지, 한 번의 GROUP BY) */
    @Query("""
            select new io.github.limjunhee.lpranking.league.repository.JoinRequestCount(r.league.id, count(r))
            from JoinRequest r
            where r.league.id in :leagueIds
            group by r.league.id
            """)
    List<JoinRequestCount> countByLeagueIds(@Param("leagueIds") Collection<Long> leagueIds);

    /** 이 회원이 신청해 둔 리그 id 중 leagueIds에 든 것 (리그 찾기의 "신청 중" 표시) */
    @Query("select r.league.id from JoinRequest r where r.user.id = :userId and r.league.id in :leagueIds")
    List<Long> findRequestedLeagueIds(@Param("userId") Long userId, @Param("leagueIds") Collection<Long> leagueIds);

    /** 리그를 지우기 전에 남은 신청을 한 번에 지운다 (LeagueUserRepository.deleteAllByLeagueId와 같은 이유로 flush·clear) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from JoinRequest r where r.league.id = :leagueId")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
