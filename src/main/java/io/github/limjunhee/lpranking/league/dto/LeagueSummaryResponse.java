package io.github.limjunhee.lpranking.league.dto;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 내 리그 목록의 한 줄 (명세 §8.2 GET /api/leagues).
 * 목록에서는 초대 코드를 보여 주지 않는다. 초대 코드는 리그 상세에서만 나온다.
 * rankingMode·visibility: 랭킹 방식과 공개 여부 (T4-4), joinPolicy: 참가 방식 (T4-6)
 * pendingRequestCount(T4-6): 내가 리그장인 리그의 대기 중인 참가 신청 수 ("참가 신청 N" 배지). 리그장이 아니면 0
 */
public record LeagueSummaryResponse(
        Long id,
        String name,
        RankingMode rankingMode,
        LeagueVisibility visibility,
        JoinPolicy joinPolicy,
        boolean isOwner,
        long memberCount,
        long playerCount,
        long pendingRequestCount
) {
}
