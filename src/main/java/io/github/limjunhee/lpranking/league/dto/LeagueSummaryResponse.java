package io.github.limjunhee.lpranking.league.dto;

import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 내 리그 목록의 한 줄 (명세 §8.2 GET /api/leagues).
 * 목록에서는 초대 코드를 보여 주지 않는다. 초대 코드는 리그 상세에서만 나온다.
 * rankingMode·visibility: 랭킹 방식과 공개 여부 (T4-4)
 */
public record LeagueSummaryResponse(
        Long id,
        String name,
        RankingMode rankingMode,
        LeagueVisibility visibility,
        boolean isOwner,
        long memberCount,
        long playerCount
) {
}
