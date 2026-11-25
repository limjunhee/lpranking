package io.github.limjunhee.lpranking.ranking.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 주간 랭킹 (명세 §8.4 GET /api/leagues/{leagueId}/ranking).
 * - weekStart: 이번 주 월요일 00:00 (한국 시간)
 * - updatedAt: 리그 플레이어 중 가장 최근에 수집한 시각. 아직 아무도 수집되지 않았으면 null
 * - rankings: RANKED는 순위순, UNRANKED는 맨 뒤
 * - rankingMode: 이 리그의 랭킹 방식 (T4-4). TIER면 rankings가 현재 점수순
 */
public record RankingResponse(
        RankingMode rankingMode,
        LocalDateTime weekStart,
        LocalDateTime updatedAt,
        List<RankingEntryResponse> rankings
) {
}
