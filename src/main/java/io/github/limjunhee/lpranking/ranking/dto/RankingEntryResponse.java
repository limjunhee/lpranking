package io.github.limjunhee.lpranking.ranking.dto;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Tier;

/**
 * 주간 랭킹의 한 줄 (명세 §8.4). UNRANKED·PENDING이면 rank·tier·division·lp·score·weeklyDelta가 모두 null이다.
 * division은 마스터 이상이면 null이다.
 */
public record RankingEntryResponse(
        Integer rank,
        Long playerId,
        String riotId,
        RankingStatus status,
        String tierDisplay,
        Tier tier,
        Division division,
        Integer lp,
        Integer score,
        Integer weeklyDelta
) {
}
