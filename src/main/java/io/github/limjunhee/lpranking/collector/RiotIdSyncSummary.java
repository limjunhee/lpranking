package io.github.limjunhee.lpranking.collector;

import java.time.Duration;

/**
 * 닉네임(Riot ID) 동기화 한 번의 결과 요약 (T3-10). 끝날 때 info 로그 한 줄로 남기고, 테스트에서 결과를 확인할 때 쓴다.
 *
 * @param targets      대상 플레이어 수 (어떤 리그에든 등록된 플레이어)
 * @param changed      Riot ID가 바뀌어 갱신한 수
 * @param unchanged    저장된 Riot ID와 같아서 그대로 둔 수
 * @param failed       Riot 오류, 응답에 이름 없음 등으로 그대로 둔 수
 * @param stoppedEarly 키 거부·종료 신호로 중간에 멈췄는지
 * @param elapsed      걸린 시간
 */
public record RiotIdSyncSummary(
        int targets,
        int changed,
        int unchanged,
        int failed,
        boolean stoppedEarly,
        Duration elapsed
) {
}
