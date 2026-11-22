package io.github.limjunhee.lpranking.ranking.dto;

/**
 * 주간 랭킹에서 플레이어의 상태 (명세 §8.4).
 * - RANKED: 솔로랭크 기록이 있어 순위를 매긴다
 * - UNRANKED: 기록이 하나도 없거나, 마지막 수집에서 솔로랭크가 없었다(시즌 초기화 후 배치 중 등). 순위 없이 맨 뒤에 둔다
 */
public enum RankingStatus {
    RANKED, UNRANKED
}
