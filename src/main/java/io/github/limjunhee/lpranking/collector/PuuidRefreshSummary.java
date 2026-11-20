package io.github.limjunhee.lpranking.collector;

import java.time.Duration;

/**
 * PUUID 재조회 결과 요약. 끝날 때 info 로그 한 줄로 남기고, 테스트에서 결과를 확인할 때 쓴다.
 *
 * @param targets      대상 플레이어 수 (모든 플레이어)
 * @param updated      PUUID 또는 표시 이름이 바뀌어 갱신한 수
 * @param unchanged    Riot 응답이 저장된 값과 같아서 그대로 둔 수
 * @param conflicts    새 PUUID가 이미 다른 플레이어 행에 있어서 건너뛴 수 (같은 계정을 새 키로 이미 등록한 경우)
 * @param failed       Riot ID를 못 찾는 등 실패해서 건너뛴 수
 * @param stoppedEarly 키 거부·종료 신호로 중간에 멈췄는지
 * @param elapsed      걸린 시간
 */
public record PuuidRefreshSummary(
        int targets,
        int updated,
        int unchanged,
        int conflicts,
        int failed,
        boolean stoppedEarly,
        Duration elapsed
) {
}
