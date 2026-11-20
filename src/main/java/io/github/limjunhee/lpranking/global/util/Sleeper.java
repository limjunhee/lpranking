package io.github.limjunhee.lpranking.global.util;

import java.time.Duration;

/**
 * "잠깐 기다리기"를 분리한 인터페이스.
 * 실제로는 Thread.sleep을 쓰고, 테스트에서는 기다리지 않고 "몇 초를 기다리려 했는지"만 기록한다.
 * (테스트가 실제로 멈추면 느려지고, 기다린 시간을 검증할 수도 없기 때문)
 *
 * 쓰는 곳: Riot 429 응답 후 Retry-After 대기(RiotApiClient), 수집기의 호출 사이 대기(RankCollectScheduler).
 * 처음에는 riot 패키지 전용이었으나, 수집기(T2-3)도 같은 방식이 필요해서 공용 위치로 옮겼다.
 */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration) throws InterruptedException;

    /** 실제로 현재 스레드를 멈추는 기본 구현 */
    static Sleeper threadSleep() {
        return duration -> Thread.sleep(duration.toMillis());
    }
}
