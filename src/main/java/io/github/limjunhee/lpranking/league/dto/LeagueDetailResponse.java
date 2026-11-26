package io.github.limjunhee.lpranking.league.dto;

import java.util.List;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 리그 상세 (명세 §8.2 GET /api/leagues/{leagueId}). 초대 코드 참가 응답(T1-5)도 이 형식을 쓴다.
 * 리그 멤버만 볼 수 있으므로 초대 코드를 포함한다 (멤버가 친구에게 코드를 공유할 수 있게).
 * rankingMode·visibility: 랭킹 방식과 공개 여부 (T4-4)
 * joinPolicy(T4-6): 참가 방식. requestPending(T4-6): 내가 이 리그에 참가 신청해 두었는지 (멤버가 아닐 때 "신청 중")
 * isMember(T4-5): 공개 리그는 멤버가 아니어도 볼 수 있다. 그때 isMember=false이고 초대 코드는 null(멤버만 받는다)
 */
public record LeagueDetailResponse(
        Long id,
        String name,
        RankingMode rankingMode,
        LeagueVisibility visibility,
        JoinPolicy joinPolicy,
        String inviteCode,
        boolean isOwner,
        boolean isMember,
        long memberCount,
        List<LeaguePlayerResponse> players,
        boolean requestPending
) {
}
