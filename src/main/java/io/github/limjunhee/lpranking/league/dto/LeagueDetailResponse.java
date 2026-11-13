package io.github.limjunhee.lpranking.league.dto;

import java.util.List;

/**
 * 리그 상세 (명세 §8.2 GET /api/leagues/{leagueId}). 초대 코드 참가 응답(T1-5)도 이 형식을 쓴다.
 * 리그 멤버만 볼 수 있으므로 초대 코드를 포함한다 (멤버가 친구에게 코드를 공유할 수 있게).
 */
public record LeagueDetailResponse(
        Long id,
        String name,
        String inviteCode,
        boolean isOwner,
        long memberCount,
        List<LeaguePlayerResponse> players
) {
}
