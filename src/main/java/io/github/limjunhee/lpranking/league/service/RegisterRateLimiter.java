package io.github.limjunhee.lpranking.league.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;

/**
 * Riot ID 등록의 사용자별 호출 횟수 제한 (T4-2).
 *
 * 등록할 때마다 Riot API를 한 번 부르고, 그 호출 한도(개인 키: 2분에 100번 등)는 10분마다 도는 수집기와 같이 쓴다.
 * 한 사람이 연타하거나 없는 Riot ID를 계속 넣으면 한도가 바닥나 다른 사람의 등록과 수집이 실패할 수 있어서,
 * Riot을 부르기 직전에 "이 사용자가 최근 window 동안 몇 번 불렀나"를 세고 넘으면 Riot 없이 바로 429로 거절한다.
 *
 * 기록은 서버 메모리에 둔다 (서버가 한 대라 충분, 새 라이브러리 없이). 재시작하면 기록이 사라지지만 1분짜리 제한이라 괜찮다.
 * 서버를 여러 대로 늘리면 서버마다 따로 세므로 Redis 같은 공용 저장소가 필요하다 (README 개선할 점).
 * 사용자마다 최근 시각을 최대 maxRequests개만 남기므로 메모리는 사용자 수에 비례해 작게 유지된다.
 */
@Component
public class RegisterRateLimiter {

    private final Clock clock;
    private final int maxRequests;
    private final Duration window;

    /** 사용자 id → 최근 window 안에 Riot 호출까지 간 등록 요청 시각들 (오래된 것부터) */
    private final ConcurrentMap<Long, Deque<Instant>> history = new ConcurrentHashMap<>();

    public RegisterRateLimiter(
            Clock clock,
            @Value("${lpranking.register-limit.max-requests}") int maxRequests,
            @Value("${lpranking.register-limit.window-seconds}") long windowSeconds) {
        if (maxRequests < 1 || windowSeconds < 1) {
            throw new IllegalArgumentException("등록 호출 제한 설정은 1 이상이어야 합니다");
        }
        this.clock = clock;
        this.maxRequests = maxRequests;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    /**
     * 한 번 쓸 수 있으면 기록하고 돌아오고, 한도를 넘었으면 REGISTER_RATE_LIMITED(429)를 던진다 (기록하지 않음).
     * 같은 사용자의 요청이 동시에 와도 compute가 사용자별로 하나씩 처리해서, 둘 다 마지막 자리를 차지하는 일이 없다.
     */
    public void acquire(Long userId) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        boolean[] allowed = {false};

        history.compute(userId, (id, times) -> {
            Deque<Instant> recent = (times == null) ? new ArrayDeque<>() : times;
            // window보다 오래된 기록은 버린다 (정확히 window 전인 기록도 지난 것으로 본다)
            while (!recent.isEmpty() && !recent.peekFirst().isAfter(cutoff)) {
                recent.pollFirst();
            }
            if (recent.size() < maxRequests) {
                recent.addLast(now);
                allowed[0] = true;
            }
            return recent;
        });

        if (!allowed[0]) {
            throw new BusinessException(ErrorCode.REGISTER_RATE_LIMITED);
        }
    }
}
