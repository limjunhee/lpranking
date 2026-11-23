package io.github.limjunhee.lpranking.ranking.dto;

/**
 * 주간 랭킹에서 플레이어의 상태 (명세 §8.4).
 * - RANKED: 솔로랭크 기록이 있어 순위를 매긴다
 * - UNRANKED: 수집해 봤는데 솔로랭크가 없다(배치 전), 또는 마지막 수집에서 솔로랭크가 없었다(시즌 초기화 후 배치 중 등). 순위 없이 맨 뒤
 * - PENDING: 등록하고 아직 한 번도 수집되지 않았다(기록 없음 + lastFetchedAt 없음). 다음 수집(최대 10분) 뒤 RANKED나 UNRANKED가 된다.
 *   "아직 모름"과 "진짜 배치 전"을 화면에서 구분하기 위해 추가 (T3-7 이후 사용자 요청, 명세 §8.4와 다름)
 */
public enum RankingStatus {
    RANKED, UNRANKED, PENDING
}
