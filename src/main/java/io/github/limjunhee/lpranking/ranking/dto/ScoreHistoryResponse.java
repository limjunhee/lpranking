package io.github.limjunhee.lpranking.ranking.dto;

import java.util.List;

/**
 * 점수 이력 (명세 §8.4 GET /api/leagues/{leagueId}/players/{playerId}/history).
 * history는 시간순이다. 기록이 하나도 없으면 빈 목록.
 */
public record ScoreHistoryResponse(
        Long playerId,
        String riotId,
        List<ScoreHistoryPoint> history
) {
}
