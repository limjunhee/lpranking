package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;

/**
 * 사용자별 등록 호출 제한 테스트 (T4-2). 시각은 직접 움직이는 가짜 Clock으로 정해서 실제로 기다리지 않는다.
 * 설정: 1분(60초)에 5번.
 */
class RegisterRateLimiterTest {

    private static final long USER = 1L;
    private static final long OTHER_USER = 2L;

    private MovableClock clock;
    private RegisterRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MovableClock(Instant.parse("2026-11-24T03:00:00Z"));
        limiter = new RegisterRateLimiter(clock, 5, 60);
    }

    private void assertLimited(long userId) {
        assertThatThrownBy(() -> limiter.acquire(userId))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REGISTER_RATE_LIMITED);
    }

    private void acquireTimes(long userId, int times) {
        for (int i = 0; i < times; i++) {
            limiter.acquire(userId);
        }
    }

    @Test
    @DisplayName("1분 안에 5번까지는 되고 6번째는 REGISTER_RATE_LIMITED(429)")
    void sixthWithinWindow_isLimited() {
        acquireTimes(USER, 5);

        assertLimited(USER);
        assertThat(ErrorCode.REGISTER_RATE_LIMITED.getStatus().value()).isEqualTo(429);
    }

    @Test
    @DisplayName("첫 기록에서 정확히 60초가 지나면 그 자리가 비어 다시 된다 (59초에는 아직 막힘)")
    void slotFreesExactlyAfterWindow() {
        acquireTimes(USER, 5);

        clock.advance(Duration.ofSeconds(59));
        assertLimited(USER);

        clock.advance(Duration.ofSeconds(1));
        assertThatCode(() -> limiter.acquire(USER)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("최근 1분을 계속 밀며 센다: 10초 간격 5번이면, 첫 기록이 지난 뒤 한 자리씩만 빈다")
    void slidingWindow() {
        for (int i = 0; i < 5; i++) {
            limiter.acquire(USER);
            clock.advance(Duration.ofSeconds(10));
        }
        // 지금 50초. 0초 기록이 빠지는 60초에 한 자리
        clock.advance(Duration.ofSeconds(10));
        limiter.acquire(USER);
        assertLimited(USER);

        // 70초: 10초 기록이 빠져 또 한 자리
        clock.advance(Duration.ofSeconds(10));
        limiter.acquire(USER);
        assertLimited(USER);
    }

    @Test
    @DisplayName("거절된 시도는 기록하지 않는다: 연타해도 1분 뒤에는 다시 된다")
    void rejectedAttemptsAreNotRecorded() {
        acquireTimes(USER, 5);
        for (int i = 0; i < 10; i++) {
            clock.advance(Duration.ofSeconds(1));
            assertLimited(USER);
        }

        // 첫 기록(0초) 기준 60초. 거절된 10번이 기록됐다면 아직 막혀 있어야 한다
        clock.advance(Duration.ofSeconds(50));
        assertThatCode(() -> limiter.acquire(USER)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("사용자끼리는 따로 센다")
    void usersAreIndependent() {
        acquireTimes(USER, 5);
        assertLimited(USER);

        assertThatCode(() -> acquireTimes(OTHER_USER, 5)).doesNotThrowAnyException();
        assertLimited(OTHER_USER);
    }

    @Test
    @DisplayName("같은 사용자의 요청 20개가 동시에 와도 정확히 5개만 통과한다")
    void concurrentRequests_onlyMaxPass() throws Exception {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    limiter.acquire(USER);
                    return true;
                } catch (BusinessException e) {
                    return false;
                }
            }));
        }
        start.countDown();
        int passed = 0;
        for (Future<Boolean> result : results) {
            if (result.get(10, TimeUnit.SECONDS)) {
                passed++;
            }
        }
        pool.shutdown();

        assertThat(passed).isEqualTo(5);
    }

    @Test
    @DisplayName("설정이 0 이하이면 시작할 때 바로 알린다")
    void invalidSettings() {
        assertThatThrownBy(() -> new RegisterRateLimiter(clock, 0, 60)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegisterRateLimiter(clock, 5, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    /** 테스트에서 시각을 직접 앞으로 옮기는 Clock */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Asia/Seoul");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
