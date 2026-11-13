package io.github.limjunhee.lpranking.riot.client;

import java.time.Duration;

/**
 * 429 응답 후 기다리는 동작을 분리한 인터페이스.
 * 실제로는 Thread.sleep을 쓰고, 테스트에서는 기다리지 않고 "몇 초를 기다리려 했는지"만 기록한다.
 * (테스트가 Retry-After만큼 실제로 멈추면 느려지고, 기다린 시간을 검증할 수도 없기 때문)
 */
@FunctionalInterface
interface Sleeper {

    void sleep(Duration duration) throws InterruptedException;
}
