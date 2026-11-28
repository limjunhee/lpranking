package io.github.limjunhee.lpranking.ranking.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import io.github.limjunhee.lpranking.league.entity.RankingMode;

/**
 * 확정된 한 주의 순위표 (T4-13 "지난 기록").
 * - weekStart(월)~weekEnd(일): 화면에 "11월 23일(월) ~ 11월 29일(일)"로 보여 준다
 * - rankingMode: 확정할 때의 랭킹 방식(그 뒤에 바꿔도 이 기록은 그대로)
 * - rankings: 이번 주 랭킹과 같은 모양(RankingEntryResponse). 지난 주에는 "수집 중"이 없고 "배치 전"만 있다
 * - previousWeekStart / nextWeekStart: 이 리그에서 확정된 바로 앞·뒤 주. 없으면 null(◀ ▶ 버튼을 끈다)
 */
public record WeeklyResultResponse(
        LocalDate weekStart,
        LocalDate weekEnd,
        RankingMode rankingMode,
        LocalDateTime finalizedAt,
        List<RankingEntryResponse> rankings,
        LocalDate previousWeekStart,
        LocalDate nextWeekStart
) {
}
