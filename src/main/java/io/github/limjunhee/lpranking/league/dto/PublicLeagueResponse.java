package io.github.limjunhee.lpranking.league.dto;

import java.time.LocalDateTime;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 리그 찾기 목록의 한 줄 (T4-5, GET /api/leagues/public).
 * 초대 코드는 넣지 않는다(공개 리그는 "참가하기"로 바로 들어오므로 필요 없고, 비공개로 바뀌면 코드가 새면 안 됨).
 * joined: 지금 로그인한 사람이 이미 이 리그의 멤버인지 ("참가함" 표시)
 * joinPolicy·requested(T4-6): 참가 방식, 내가 참가 신청해 두었는지 ("신청 중" 표시)
 */
public record PublicLeagueResponse(
        Long id,
        String name,
        RankingMode rankingMode,
        JoinPolicy joinPolicy,
        String ownerNickname,
        long memberCount,
        long playerCount,
        LocalDateTime createdAt,
        boolean joined,
        boolean requested
) {
}
