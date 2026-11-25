package io.github.limjunhee.lpranking.league.entity;

/**
 * 리그의 랭킹 방식 (T4-4). 리그를 만들 때 고르고, 리그장이 나중에 바꿀 수 있다.
 * - WEEKLY_GAIN: 이번 주 점수 상승량 순서 (원래 방식, 기본값)
 * - TIER: 지금 티어(절대 점수)가 높은 순서
 * 어느 쪽이든 순위표에는 "이번 주" 상승량 칸이 그대로 나온다. 바꿔도 기록은 그대로이고 정렬만 바뀐다.
 */
public enum RankingMode {
    WEEKLY_GAIN,
    TIER
}
