package io.github.limjunhee.lpranking.collector;

/**
 * 플레이어 한 명을 수집한 결과.
 * 테스트에서 어떤 경로를 탔는지 확인하고, 스케줄러(T2-3)가 "이번 수집에서 몇 명 바뀌었나"를 로그로 남길 때 쓴다.
 */
public enum RankCollectResult {
    /** 처음 수집했거나 랭크가 바뀌어서 새 스냅샷을 저장함 */
    SAVED,
    /** 가장 최근 스냅샷과 티어·디비전·LP·승·패가 모두 같아서 저장하지 않음 */
    UNCHANGED,
    /** 솔로랭크 기록이 없어서(배치 전) 저장하지 않음 */
    UNRANKED
}
