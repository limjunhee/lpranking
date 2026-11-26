package io.github.limjunhee.lpranking.league.dto;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 리그 생성 응답 (명세 §8.2).
 * 막 만든 리그라서 리그장 본인만 있고(memberCount 1) 등록된 플레이어는 없다(playerCount 0).
 * rankingMode·visibility: 랭킹 방식과 공개 여부 (T4-4)
 */
public record LeagueCreateResponse(
        Long id,
        String name,
        RankingMode rankingMode,
        LeagueVisibility visibility,
        JoinPolicy joinPolicy,
        String inviteCode,
        boolean isOwner,
        long memberCount,
        long playerCount
) {
}
