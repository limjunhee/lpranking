package io.github.limjunhee.lpranking.league.dto;

/**
 * 내 리그 목록의 한 줄 (명세 §8.2 GET /api/leagues).
 * 목록에서는 초대 코드를 보여 주지 않는다. 초대 코드는 리그 상세에서만 나온다.
 */
public record LeagueSummaryResponse(
        Long id,
        String name,
        boolean isOwner,
        long memberCount,
        long playerCount
) {
}
