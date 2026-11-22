package io.github.limjunhee.lpranking.ranking.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.ranking.dto.RankingResponse;
import io.github.limjunhee.lpranking.ranking.service.RankingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 랭킹 API (명세 §8.4). 로그인이 필요하고, 리그 멤버인지는 서비스가 확인한다.
 */
@Tag(name = "랭킹", description = "리그 주간 랭킹")
@RestController
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;

    @Operation(summary = "주간 랭킹",
            description = "이번 주 월요일 00:00(한국 시간) 이후 점수 상승량 순위. 리그 멤버만 볼 수 있다. "
                    + "기록이 없거나 지금 배치 중인 플레이어는 UNRANKED로 맨 뒤에 둔다.")
    @GetMapping("/api/leagues/{leagueId}/ranking")
    public RankingResponse getWeeklyRanking(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return rankingService.getWeeklyRanking(userId, leagueId);
    }
}
