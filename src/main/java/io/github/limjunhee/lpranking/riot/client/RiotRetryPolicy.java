package io.github.limjunhee.lpranking.riot.client;

import java.time.Duration;

/**
 * 429(호출 한도 초과) 응답을 받았을 때 몇 번까지, 얼마나 오래 기다렸다가 다시 시도할지 (명세 §7.4).
 * 호출하는 쪽이 상황에 맞게 고른다.
 */
public enum RiotRetryPolicy {

    /**
     * 사용자가 기다리는 요청 (Riot ID 등록 등): 1번만 재시도하고, 그래도 안 되면 바로 503.
     * Retry-After가 5초를 넘으면 기다리지 않고 바로 503 (결정 D2, 운영 Nginx 기본 타임아웃 60초 대비).
     */
    USER_REQUEST(1, Duration.ofSeconds(5)),

    /** 백그라운드 작업 (수집기, PUUID 재조회): 최대 3번 재시도, Retry-After만큼 그대로 기다린다 */
    BACKGROUND(3, null);

    private final int maxRetries;

    /** 한 번에 기다릴 수 있는 최대 시간. null이면 제한 없음 */
    private final Duration maxWait;

    RiotRetryPolicy(int maxRetries, Duration maxWait) {
        this.maxRetries = maxRetries;
        this.maxWait = maxWait;
    }

    public int maxRetries() {
        return maxRetries;
    }

    /** 이만큼 기다려도 되는지. 상한과 같으면 기다린다 (5초는 기다리고, 6초부터 포기) */
    public boolean canWait(Duration waitTime) {
        return maxWait == null || waitTime.compareTo(maxWait) <= 0;
    }
}
