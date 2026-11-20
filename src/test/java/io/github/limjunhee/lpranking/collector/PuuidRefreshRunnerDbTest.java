package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;

/**
 * PUUID 재조회가 실제 DB의 players 행을 바꾸는지 확인한다 (명세 §7.5). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * 테스트 설정은 재조회가 꺼져 있어서 빈이 없으므로, 실제 저장소·트랜잭션 관리자로 직접 만들어 한 번 실행한다.
 * Riot은 @MockitoBean 가짜, 대기는 하지 않는다.
 */
@SpringBootTest
@Transactional
class PuuidRefreshRunnerDbTest {

    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private ApplicationContext context;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private PuuidRefreshRunner runner;

    @BeforeEach
    void setUp() {
        runner = new PuuidRefreshRunner(playerRepository, riotApiClient, transactionManager,
                duration -> { }, Duration.ofMillis(1300), false);
    }

    private void givenAccount(String gameName, String tagLine, RiotAccountResponse account) {
        given(riotApiClient.getAccountByRiotId(gameName, tagLine, RiotRetryPolicy.BACKGROUND)).willReturn(account);
    }

    @Test
    @DisplayName("새 키 기준 PUUID로 같은 행을 갱신한다 (id 유지). 표시 이름도 Riot 표기로 맞춘다")
    void updatesRowInPlace() {
        Long id = playerRepository.save(Player.create("dev-key-puuid", "hide on bush", "kr1")).getId();
        givenAccount("hide on bush", "kr1", new RiotAccountResponse("personal-key-puuid", "Hide on bush", "KR1"));

        PuuidRefreshSummary summary = runner.runOnce();

        assertThat(summary.updated()).isEqualTo(1);
        Player player = playerRepository.findByPuuid("personal-key-puuid").orElseThrow();
        // 같은 행이 바뀌므로 리그 등록·스냅샷 연결은 그대로다
        assertThat(player.getId()).isEqualTo(id);
        assertThat(player.getRiotId()).isEqualTo("Hide on bush#KR1");
        assertThat(playerRepository.findByPuuid("dev-key-puuid")).isEmpty();
    }

    @Test
    @DisplayName("새 PUUID를 가진 행이 이미 있으면 그 플레이어는 건너뛰고, 두 행 모두 그대로 둔다")
    void skipsConflictInDb() {
        Player old = playerRepository.save(Player.create("dev-key-puuid", "Faker", "KR1"));
        Player alreadyRegistered = playerRepository.save(Player.create("personal-key-puuid", "Faker", "KR1"));
        // 두 행 모두 같은 Riot ID라서, 새 키로 물으면 둘 다 같은 PUUID를 받는다
        givenAccount("Faker", "KR1", new RiotAccountResponse("personal-key-puuid", "Faker", "KR1"));

        PuuidRefreshSummary summary = runner.runOnce();

        assertThat(summary.conflicts()).isEqualTo(1);
        assertThat(summary.unchanged()).isEqualTo(1);
        assertThat(playerRepository.findById(old.getId()).orElseThrow().getPuuid()).isEqualTo("dev-key-puuid");
        assertThat(playerRepository.findById(alreadyRegistered.getId()).orElseThrow().getPuuid())
                .isEqualTo("personal-key-puuid");
    }

    @Test
    @DisplayName("재조회가 꺼진 설정(테스트 기본값)에서는 재조회 빈이 없다 (앱을 켜도 실행되지 않음)")
    void disabledInTests() {
        assertThat(context.getBeanProvider(PuuidRefreshRunner.class).getIfAvailable()).isNull();
    }
}
