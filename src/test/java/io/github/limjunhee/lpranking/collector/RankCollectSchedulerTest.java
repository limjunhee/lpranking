package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;

/**
 * 수집 한 바퀴 테스트 (명세 §7.3). DB·Riot 없이, 대상 조회와 한 명 수집을 가짜 객체로 바꿔서
 * "전원 호출, 사이마다 대기, 한 명 실패해도 계속, 키 만료면 멈춤"만 확인한다.
 * 대기는 실제로 하지 않고 몇 번, 얼마나 기다리려 했는지만 기록한다 (Sleeper).
 */
@ExtendWith(MockitoExtension.class)
class RankCollectSchedulerTest {

    private static final Duration DELAY = Duration.ofMillis(1300);

    @Mock
    private LeaguePlayerRepository leaguePlayerRepository;
    @Mock
    private RankCollectService rankCollectService;

    private final List<Duration> sleeps = new ArrayList<>();
    private RankCollectScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new RankCollectScheduler(leaguePlayerRepository, rankCollectService, sleeps::add, DELAY);
    }

    @AfterEach
    void clearInterruptFlag() {
        // 인터럽트 테스트가 남긴 표시가 다른 테스트에 번지지 않게 지운다
        Thread.interrupted();
    }

    @Test
    @DisplayName("대상 전원을 id 순서로 수집하고, 사이마다 1.3초씩 쉬며(N명이면 N-1번), 결과를 요약한다")
    void collectsAllWithDelay() {
        given(leaguePlayerRepository.findDistinctPlayerIds()).willReturn(List.of(1L, 2L, 3L));
        given(rankCollectService.collect(1L)).willReturn(RankCollectResult.SAVED);
        given(rankCollectService.collect(2L)).willReturn(RankCollectResult.UNCHANGED);
        given(rankCollectService.collect(3L)).willReturn(RankCollectResult.UNRANKED);

        RankCollectRoundSummary summary = scheduler.runOnce();

        InOrder order = inOrder(rankCollectService);
        order.verify(rankCollectService).collect(1L);
        order.verify(rankCollectService).collect(2L);
        order.verify(rankCollectService).collect(3L);
        assertThat(sleeps).containsExactly(DELAY, DELAY);
        assertThat(summary.targets()).isEqualTo(3);
        assertThat(summary.saved()).isEqualTo(1);
        assertThat(summary.unchanged()).isEqualTo(1);
        assertThat(summary.unranked()).isEqualTo(1);
        assertThat(summary.failed()).isZero();
        assertThat(summary.stoppedEarly()).isFalse();
    }

    @Test
    @DisplayName("한 명이 실패해도(Riot 오류, 호출 한도, 모르는 값) 로그만 남기고 다음 플레이어로 진행한다")
    void continuesAfterFailure() {
        given(leaguePlayerRepository.findDistinctPlayerIds()).willReturn(List.of(1L, 2L, 3L, 4L));
        given(rankCollectService.collect(1L)).willThrow(new RiotApiException(ErrorCode.RIOT_API_ERROR));
        given(rankCollectService.collect(2L)).willThrow(new RiotApiException(ErrorCode.RIOT_RATE_LIMITED));
        given(rankCollectService.collect(3L)).willThrow(new IllegalArgumentException("Riot 응답의 티어 값을 알 수 없습니다"));
        given(rankCollectService.collect(4L)).willReturn(RankCollectResult.SAVED);

        RankCollectRoundSummary summary = scheduler.runOnce();

        verify(rankCollectService).collect(4L);
        assertThat(summary.failed()).isEqualTo(3);
        assertThat(summary.saved()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isFalse();
    }

    @Test
    @DisplayName("Riot이 API 키를 거부하면(키 만료) 남은 플레이어는 부르지 않고 이번 바퀴를 멈춘다")
    void stopsWhenApiKeyInvalid() {
        given(leaguePlayerRepository.findDistinctPlayerIds()).willReturn(List.of(1L, 2L, 3L));
        given(rankCollectService.collect(1L)).willReturn(RankCollectResult.SAVED);
        given(rankCollectService.collect(2L)).willThrow(new RiotApiException(ErrorCode.RIOT_API_KEY_INVALID));

        RankCollectRoundSummary summary = scheduler.runOnce();

        verify(rankCollectService, never()).collect(3L);
        assertThat(summary.saved()).isEqualTo(1);
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isTrue();
    }

    @Test
    @DisplayName("수집 대상이 없으면 아무도 부르지 않고 기다리지도 않는다")
    void noTargets() {
        given(leaguePlayerRepository.findDistinctPlayerIds()).willReturn(List.of());

        RankCollectRoundSummary summary = scheduler.runOnce();

        verify(rankCollectService, never()).collect(anyLong());
        assertThat(sleeps).isEmpty();
        assertThat(summary.targets()).isZero();
    }

    @Test
    @DisplayName("대기 중 종료 신호(인터럽트)가 오면 이번 바퀴를 멈추고, 인터럽트 표시를 다시 세운다")
    void stopsWhenInterrupted() {
        scheduler = new RankCollectScheduler(leaguePlayerRepository, rankCollectService, duration -> {
            throw new InterruptedException();
        }, DELAY);
        given(leaguePlayerRepository.findDistinctPlayerIds()).willReturn(List.of(1L, 2L));
        given(rankCollectService.collect(1L)).willReturn(RankCollectResult.SAVED);

        RankCollectRoundSummary summary = scheduler.runOnce();

        verify(rankCollectService, never()).collect(2L);
        assertThat(summary.stoppedEarly()).isTrue();
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }
}
