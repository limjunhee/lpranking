package io.github.limjunhee.lpranking.ranking.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 명예의 전당 (T4-14). 확정된 주 결과(T4-13)를 읽어서 만든다.
 * - champions: 주간 1위(상승량 1위, 상승량 > 0) 횟수 순위. 같은 플레이어는 Riot ID가 바뀌어도 하나로 묶고 지금 Riot ID로 보여 준다
 * - best: 역대 한 주 최고 상승 (없으면 null)
 * - weeks: 최근 주부터 주마다 1위. winners가 비어 있으면 그 주는 우승자 없음(아무도 오르지 않음). 공동 우승이면 여럿.
 *   이름은 그 주에 확정된 Riot ID 그대로
 */
public record HallOfFameResponse(
        List<Champion> champions,
        BestRecord best,
        List<Week> weeks
) {

    /** 우승 횟수 순위의 한 줄: 우승 횟수, 우승한 주 가운데 가장 큰 상승량 */
    public record Champion(Long playerId, String riotId, int wins, int bestDelta) {
    }

    /** 한 주의 1위 (공동 우승이면 같은 주에 여럿) */
    public record Winner(Long playerId, String riotId, int weeklyDelta) {
    }

    /** 확정된 한 주와 그 주의 1위들 */
    public record Week(LocalDate weekStart, LocalDate weekEnd, List<Winner> winners) {
    }

    /** 역대 최고 상승: 어느 주에 누가 얼마나 */
    public record BestRecord(LocalDate weekStart, LocalDate weekEnd, Long playerId, String riotId, int weeklyDelta) {
    }
}
