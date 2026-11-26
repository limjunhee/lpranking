package io.github.limjunhee.lpranking.league.repository;

/** 리그별 대기 중인 참가 신청 수 (T4-6, 조회 전용 결과). 내 리그 목록의 "참가 신청 N" 배지에 쓴다 */
public record JoinRequestCount(Long leagueId, Long requestCount) {
}
