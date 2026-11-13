package io.github.limjunhee.lpranking.riot.client;

/**
 * 429(호출 한도 초과) 응답을 받았을 때 몇 번까지 다시 시도할지 (명세 §7.4).
 * 호출하는 쪽이 상황에 맞게 고른다.
 */
public enum RiotRetryPolicy {

    /** 사용자가 기다리는 요청 (Riot ID 등록 등): 1번만 재시도하고, 그래도 안 되면 바로 503 */
    USER_REQUEST(1),

    /** 백그라운드 작업 (수집기, PUUID 재조회): 최대 3번 재시도 */
    BACKGROUND(3);

    private final int maxRetries;

    RiotRetryPolicy(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public int maxRetries() {
        return maxRetries;
    }
}
