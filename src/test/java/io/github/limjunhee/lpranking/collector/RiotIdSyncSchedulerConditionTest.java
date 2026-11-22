package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;

/**
 * 닉네임 동기화 켜고 끄기 테스트 (T3-10 "꺼져 있으면 빈 없음"). 수집기와 같은 스위치를 쓴다.
 * 앱 전체를 띄우지 않고 가짜 의존성만 담은 작은 컨텍스트로 조건만 확인한다(@EnableScheduling 없음 → 실제로 돌지 않음).
 */
class RiotIdSyncSchedulerConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(LeaguePlayerRepository.class, () -> mock(LeaguePlayerRepository.class))
            .withBean(PlayerRepository.class, () -> mock(PlayerRepository.class))
            .withBean(RiotApiClient.class, () -> mock(RiotApiClient.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
            .withPropertyValues("lpranking.collector.request-delay-ms=1300", "lpranking.riot-id-sync.cron=0 0 4 * * *")
            .withUserConfiguration(RiotIdSyncScheduler.class);

    @Test
    @DisplayName("COLLECTOR_ENABLED(lpranking.collector.enabled)=true면 닉네임 동기화도 만들어진다")
    void enabled() {
        contextRunner.withPropertyValues("lpranking.collector.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(RiotIdSyncScheduler.class));
    }

    @Test
    @DisplayName("false이거나 설정이 없으면 닉네임 동기화 자체가 없다")
    void disabled() {
        contextRunner.withPropertyValues("lpranking.collector.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(RiotIdSyncScheduler.class));
        contextRunner
                .run(context -> assertThat(context).doesNotHaveBean(RiotIdSyncScheduler.class));
    }
}
