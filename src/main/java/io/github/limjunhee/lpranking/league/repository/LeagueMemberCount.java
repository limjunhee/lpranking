package io.github.limjunhee.lpranking.league.repository;

/**
 * 리그별 참가 회원 수 (조회 전용 결과).
 * 내 리그 목록에서 리그마다 count 쿼리를 따로 날리지 않고(N+1), 한 번의 GROUP BY 쿼리로 받기 위해 쓴다.
 */
public record LeagueMemberCount(Long leagueId, Long memberCount) {
}
