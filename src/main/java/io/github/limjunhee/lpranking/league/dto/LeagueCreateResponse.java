package io.github.limjunhee.lpranking.league.dto;

/**
 * 리그 생성 응답 (명세 §8.2).
 * 막 만든 리그라서 리그장 본인만 있고(memberCount 1) 등록된 플레이어는 없다(playerCount 0).
 */
public record LeagueCreateResponse(
        Long id,
        String name,
        String inviteCode,
        boolean isOwner,
        long memberCount,
        long playerCount
) {
}
