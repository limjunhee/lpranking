package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;

/**
 * PUUID 재조회 흐름 테스트 (명세 §7.5). DB·Riot 없이 저장소와 Riot 클라이언트를 가짜로 바꿨다.
 * TransactionTemplate은 가짜 트랜잭션 관리자 위에서 돌고, 대기는 실제로 하지 않고 기록만 한다.
 * 실제 DB에 PUUID가 바뀌는지는 PuuidRefreshRunnerDbTest가 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class PuuidRefreshRunnerTest {

    private static final Duration DELAY = Duration.ofMillis(1300);

    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private RiotApiClient riotApiClient;
    @Mock
    private PlatformTransactionManager transactionManager;

    private final List<Duration> sleeps = new ArrayList<>();
    private PuuidRefreshRunner runner;
    private Player faker;
    private Player chovy;

    @BeforeEach
    void setUp() {
        runner = new PuuidRefreshRunner(playerRepository, riotApiClient, transactionManager, sleeps::add, DELAY, false);
        faker = player(1L, "old-puuid-1", "Hide on bush", "KR1");
        chovy = player(2L, "old-puuid-2", "Chovy", "KR1");
        given(playerRepository.findAll(any(Sort.class))).willReturn(List.of(faker, chovy));
    }

    private static Player player(Long id, String puuid, String gameName, String tagLine) {
        Player player = Player.create(puuid, gameName, tagLine);
        ReflectionTestUtils.setField(player, "id", id);
        return player;
    }

    private void givenAccount(Player player, RiotAccountResponse account) {
        given(riotApiClient.getAccountByRiotId(player.getGameName(), player.getTagLine(), RiotRetryPolicy.BACKGROUND))
                .willReturn(account);
    }

    @Test
    @DisplayName("저장된 Riot ID로 다시 조회해 PUUID가 바뀐 플레이어는 갱신하고, 같으면 그대로 둔다. 사이마다 1.3초 쉰다")
    void updatesChangedPuuid() {
        givenAccount(faker, new RiotAccountResponse("new-puuid-1", "Hide on bush", "KR1"));
        givenAccount(chovy, new RiotAccountResponse("old-puuid-2", "Chovy", "KR1"));
        given(playerRepository.findById(1L)).willReturn(Optional.of(faker));
        given(playerRepository.findById(2L)).willReturn(Optional.of(chovy));
        given(playerRepository.findByPuuid("new-puuid-1")).willReturn(Optional.empty());

        PuuidRefreshSummary summary = runner.runOnce();

        assertThat(faker.getPuuid()).isEqualTo("new-puuid-1");
        assertThat(chovy.getPuuid()).isEqualTo("old-puuid-2");
        verify(playerRepository).saveAndFlush(faker);
        verify(playerRepository, never()).saveAndFlush(chovy);
        assertThat(sleeps).containsExactly(DELAY);
        assertThat(summary.targets()).isEqualTo(2);
        assertThat(summary.updated()).isEqualTo(1);
        assertThat(summary.unchanged()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isFalse();
    }

    @Test
    @DisplayName("Riot ID를 못 찾는 플레이어(그사이 이름을 바꾼 사람)는 로그만 남기고 다음 플레이어로 진행한다")
    void continuesWhenAccountNotFound() {
        given(riotApiClient.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.BACKGROUND))
                .willThrow(new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND));
        givenAccount(chovy, new RiotAccountResponse("new-puuid-2", "Chovy", "KR1"));
        given(playerRepository.findById(2L)).willReturn(Optional.of(chovy));
        given(playerRepository.findByPuuid("new-puuid-2")).willReturn(Optional.empty());

        PuuidRefreshSummary summary = runner.runOnce();

        assertThat(faker.getPuuid()).isEqualTo("old-puuid-1");
        assertThat(chovy.getPuuid()).isEqualTo("new-puuid-2");
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.updated()).isEqualTo(1);
    }

    @Test
    @DisplayName("Riot이 API 키를 거부하면 남은 플레이어는 부르지 않고 바로 멈춘다")
    void stopsWhenApiKeyInvalid() {
        given(riotApiClient.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.BACKGROUND))
                .willThrow(new RiotApiException(ErrorCode.RIOT_API_KEY_INVALID));

        PuuidRefreshSummary summary = runner.runOnce();

        verify(riotApiClient, never()).getAccountByRiotId(eq("Chovy"), anyString(), any());
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isTrue();
    }

    @Test
    @DisplayName("새 PUUID가 이미 다른 플레이어 행에 있으면(같은 계정을 새 키로 이미 등록) 합치지 않고 건너뛴다")
    void skipsConflict() {
        givenAccount(faker, new RiotAccountResponse("new-puuid-1", "Hide on bush", "KR1"));
        givenAccount(chovy, new RiotAccountResponse("old-puuid-2", "Chovy", "KR1"));
        given(playerRepository.findById(1L)).willReturn(Optional.of(faker));
        given(playerRepository.findById(2L)).willReturn(Optional.of(chovy));
        given(playerRepository.findByPuuid("new-puuid-1"))
                .willReturn(Optional.of(player(99L, "new-puuid-1", "Hide on bush", "KR1")));

        PuuidRefreshSummary summary = runner.runOnce();

        assertThat(faker.getPuuid()).isEqualTo("old-puuid-1");
        verify(playerRepository, never()).saveAndFlush(faker);
        assertThat(summary.conflicts()).isEqualTo(1);
        assertThat(summary.unchanged()).isEqualTo(1);
    }
}
