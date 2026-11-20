package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;

/**
 * PUUID 재조회 켜고 끄기 테스트 (명세 §7.5 "`lpranking.puuid-refresh-on-startup=true`일 때만", T2-4 완료 조건).
 *
 * 스케줄러 조건 테스트와 같은 방식이다. 작은 Spring 컨텍스트에 재조회 클래스와 가짜 의존성만 넣고 빈이 생기는지만 본다.
 * ApplicationContextRunner는 ApplicationRunner를 실행하지 않으므로, 빈이 생겨도 실제 재조회는 돌지 않는다.
 */
class PuuidRefreshRunnerConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(PlayerRepository.class, () -> mock(PlayerRepository.class))
            .withBean(RiotApiClient.class, () -> mock(RiotApiClient.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
            .withPropertyValues("lpranking.collector.request-delay-ms=1300", "lpranking.collector.enabled=false")
            .withUserConfiguration(PuuidRefreshRunner.class);

    @Test
    @DisplayName("lpranking.puuid-refresh-on-startup=true면 재조회 빈이 만들어진다")
    void enabled() {
        contextRunner.withPropertyValues("lpranking.puuid-refresh-on-startup=true")
                .run(context -> assertThat(context).hasSingleBean(PuuidRefreshRunner.class));
    }

    @Test
    @DisplayName("false이거나 설정이 없으면 재조회 빈 자체가 없다 (앱을 켤 때마다 Riot을 부르지 않음)")
    void disabled() {
        contextRunner.withPropertyValues("lpranking.puuid-refresh-on-startup=false")
                .run(context -> assertThat(context).doesNotHaveBean(PuuidRefreshRunner.class));
        contextRunner
                .run(context -> assertThat(context).doesNotHaveBean(PuuidRefreshRunner.class));
    }
}
