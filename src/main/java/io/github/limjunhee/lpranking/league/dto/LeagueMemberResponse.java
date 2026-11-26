package io.github.limjunhee.lpranking.league.dto;

import java.time.LocalDateTime;

/**
 * 리그 멤버 한 명 (T4-6, GET /api/leagues/{leagueId}/members, 멤버만 볼 수 있음).
 * 닉네임만 내보내고 이메일은 내보내지 않는다. owner: 리그장인지
 */
public record LeagueMemberResponse(
        Long userId,
        String nickname,
        boolean owner,
        LocalDateTime joinedAt
) {
}
