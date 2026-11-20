package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;

/**
 * 수집기 켜고 끄기 테스트 (명세 §7.3 "lpranking.collector.enabled = true일 때만 동작").
 *
 * 앱 전체를 띄우지 않고, 스케줄러와 가짜 의존성만 담은 작은 Spring 컨텍스트로 조건만 확인한다.
 * 이 컨텍스트에는 @EnableScheduling이 없어서 스케줄이 실제로 돌지 않는다 (테스트 중 Riot 호출 방지).
 */
class RankCollectSchedulerConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(LeaguePlayerRepository.class, () -> mock(LeaguePlayerRepository.class))
            .withBean(RankCollectService.class, () -> mock(RankCollectService.class))
            .withPropertyValues("lpranking.collector.interval-ms=600000", "lpranking.collector.request-delay-ms=1300")
            .withUserConfiguration(RankCollectScheduler.class);

    @Test
    @DisplayName("lpranking.collector.enabled=true면 스케줄러가 만들어진다")
    void enabled() {
        contextRunner.withPropertyValues("lpranking.collector.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(RankCollectScheduler.class));
    }

    @Test
    @DisplayName("false이거나 설정이 없으면 스케줄러 자체가 없다 (10분마다 깨어나지도 않음)")
    void disabled() {
        contextRunner.withPropertyValues("lpranking.collector.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(RankCollectScheduler.class));
        contextRunner
                .run(context -> assertThat(context).doesNotHaveBean(RankCollectScheduler.class));
    }
}
