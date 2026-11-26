package io.github.limjunhee.lpranking.league.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.limjunhee.lpranking.league.entity.LeagueUser;

public interface LeagueUserRepository extends JpaRepository<LeagueUser, Long> {

    /** 이 회원의 이 리그 참가 기록 (역할 확인 등에 쓴다) */
    Optional<LeagueUser> findByLeagueIdAndUserId(Long leagueId, Long userId);

    /** 이 회원이 이 리그의 멤버인지 (권한 검사, 중복 참가 확인). 엔티티를 가져오지 않고 존재 여부만 묻는다. */
    boolean existsByLeagueIdAndUserId(Long leagueId, Long userId);

    /** 리그의 참가 회원 수 */
    long countByLeagueId(Long leagueId);

    /** 이 회원이 참가한 리그 id 중 leagueIds에 든 것 (T4-5 리그 찾기의 "참가함" 표시, 한 번의 쿼리) */
    @Query("select lu.league.id from LeagueUser lu where lu.user.id = :userId and lu.league.id in :leagueIds")
    List<Long> findJoinedLeagueIds(@Param("userId") Long userId, @Param("leagueIds") Collection<Long> leagueIds);

    /**
     * 내가 참가한 리그 목록. 참가한 순서(먼저 참가한 리그가 앞)로 정렬한다.
     * join fetch: 리그 정보를 한 번에 가져와서, 목록을 돌며 리그마다 SELECT가 나가지 않게 한다(N+1 방지).
     */
    @Query("select lu from LeagueUser lu join fetch lu.league where lu.user.id = :userId order by lu.id")
    List<LeagueUser> findAllWithLeagueByUserId(@Param("userId") Long userId);

    /** 리그 멤버 목록 (T4-6 멤버 카드): 회원 닉네임까지 한 번에(N+1 방지), 참가한 순서 */
    @Query("select lu from LeagueUser lu join fetch lu.user where lu.league.id = :leagueId order by lu.id")
    List<LeagueUser> findAllWithUserByLeagueId(@Param("leagueId") Long leagueId);

    /** 여러 리그의 참가 회원 수를 한 번의 GROUP BY 쿼리로 센다 */
    @Query("""
            select new io.github.limjunhee.lpranking.league.repository.LeagueMemberCount(lu.league.id, count(lu))
            from LeagueUser lu
            where lu.league.id in :leagueIds
            group by lu.league.id
            """)
    List<LeagueMemberCount> countMembersByLeagueIds(@Param("leagueIds") Collection<Long> leagueIds);

    /**
     * 리그 삭제 전에 참가 회원 기록을 한 번에 지운다 (명세 §8.2).
     * 엔티티를 하나씩 불러와 지우지 않고 DELETE 쿼리 한 번으로 처리한다.
     *
     * 이런 일괄 DELETE는 DB만 바꾸고 영속성 컨텍스트(JPA가 메모리에 들고 있는 엔티티)는 그대로 둔다.
     * 그래서 같은 트랜잭션에서 이미 불러온 LeagueUser가 "지워진 리그를 가리키는 엔티티"로 남아,
     * 이어서 리그를 지울 때 flush 단계에서 TransientPropertyValueException이 난다 (테스트로 확인).
     * - flushAutomatically: DELETE 전에 아직 DB에 안 보낸 변경(INSERT 등)을 먼저 보낸다
     * - clearAutomatically: DELETE 후 영속성 컨텍스트를 비워, 메모리에 남은 엔티티와 DB가 어긋나지 않게 한다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from LeagueUser lu where lu.league.id = :leagueId")
    void deleteAllByLeagueId(@Param("leagueId") Long leagueId);
}
