package io.github.limjunhee.lpranking.ranking.dto;

import java.time.LocalDateTime;

/**
 * 점수 이력 그래프의 점 하나 (명세 §8.4). 그래프의 Y축은 score, 툴팁은 tierDisplay(예: "골드 2 50LP").
 */
public record ScoreHistoryPoint(
        LocalDateTime capturedAt,
        int score,
        String tierDisplay
) {
}
