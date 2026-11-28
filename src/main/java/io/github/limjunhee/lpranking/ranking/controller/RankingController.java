package io.github.limjunhee.lpranking.ranking.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.ranking.dto.HallOfFameResponse;
import io.github.limjunhee.lpranking.ranking.dto.RankingResponse;
import io.github.limjunhee.lpranking.ranking.dto.ScoreHistoryResponse;
import io.github.limjunhee.lpranking.ranking.dto.WeeklyResultResponse;
import io.github.limjunhee.lpranking.ranking.service.HallOfFameService;
import io.github.limjunhee.lpranking.ranking.service.RankingService;
import io.github.limjunhee.lpranking.ranking.service.ScoreHistoryService;
import io.github.limjunhee.lpranking.ranking.service.WeeklyResultService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

/**
 * 랭킹 API (명세 §8.4): 주간 랭킹(T3-1), 점수 이력(T3-2). 로그인이 필요하고, 권한은 서비스가 확인한다.
 */
@Tag(name = "랭킹", description = "리그 주간 랭킹, 플레이어 점수 이력, 지난 기록(T4-13), 명예의 전당(T4-14)")
@RestController
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;
    private final ScoreHistoryService scoreHistoryService;
    private final WeeklyResultService weeklyResultService;
    private final HallOfFameService hallOfFameService;

    @Operation(summary = "주간 랭킹",
            description = "이번 주 월요일 00:00(한국 시간) 이후 점수 상승량 순위. 리그 멤버만 볼 수 있다. "
                    + "기록이 없거나 지금 배치 중인 플레이어는 UNRANKED로 맨 뒤에 둔다.")
    @GetMapping("/api/leagues/{leagueId}/ranking")
    public RankingResponse getWeeklyRanking(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return rankingService.getWeeklyRanking(userId, leagueId);
    }

    /**
     * days는 1~90. 벗어나면 몰래 고치지 않고 400(INVALID_INPUT)으로 알려 준다.
     * 파라미터의 @Min·@Max는 Spring MVC의 메서드 검증이 확인하고, 실패하면 GlobalExceptionHandler가 INVALID_INPUT으로 바꾼다.
     */
    @Operation(summary = "점수 이력",
            description = "최근 days일(기본 30, 최대 90) 점수 변화를 시간순으로. 리그 멤버만, 이 리그에 등록된 플레이어만 볼 수 있다. "
                    + "기간 시작 직전 기록이 있으면 기간 시작 시각의 점으로 맨 앞에 넣는다.")
    @GetMapping("/api/leagues/{leagueId}/players/{playerId}/history")
    public ScoreHistoryResponse getScoreHistory(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long leagueId,
            @PathVariable Long playerId,
            @RequestParam(defaultValue = "" + ScoreHistoryService.DEFAULT_DAYS)
            @Min(1) @Max(ScoreHistoryService.MAX_DAYS) int days) {
        return scoreHistoryService.getHistory(userId, leagueId, playerId, days);
    }

    /** weekStart는 yyyy-MM-dd. 형식이 틀리면 400(INVALID_INPUT). 월요일이 아니면 그 날짜가 든 주로 본다 */
    @Operation(summary = "지난 기록 (확정된 주 결과)",
            description = "T4-13. weekStart(yyyy-MM-dd)가 없으면 가장 최근 확정된 주. 이번 주 랭킹과 같은 사람이 볼 수 있다. "
                    + "확정된 주가 없으면 404 WEEKLY_RESULT_NOT_FOUND. 앞·뒤 확정된 주 날짜를 함께 준다.")
    @GetMapping("/api/leagues/{leagueId}/weekly-results")
    public WeeklyResultResponse getWeeklyResult(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long leagueId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        return weeklyResultService.getResult(userId, leagueId, weekStart);
    }

    @Operation(summary = "명예의 전당",
            description = "T4-14. 확정된 주 결과에서 주간 상승량 1위(상승량 > 0, 공동 우승 포함)의 우승 횟수 순위·역대 최고·주별 우승 기록. "
                    + "기록이 없으면 빈 목록. 이번 주 랭킹과 같은 사람이 볼 수 있다.")
    @GetMapping("/api/leagues/{leagueId}/hall-of-fame")
    public HallOfFameResponse getHallOfFame(@AuthenticationPrincipal Long userId, @PathVariable Long leagueId) {
        return hallOfFameService.getHallOfFame(userId, leagueId);
    }
}
