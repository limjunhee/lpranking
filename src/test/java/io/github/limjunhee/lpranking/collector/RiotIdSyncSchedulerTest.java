package io.github.limjunhee.lpranking.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.service.LeagueService;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 닉네임(Riot ID) 동기화 테스트 (명세 §10 T3-10). 테스트 DB를 쓰고 테스트마다 롤백한다.
 * 테스트 설정은 수집기가 꺼져 있어서 빈이 없으므로, 실제 저장소·트랜잭션 관리자로 직접 만들어 한 번 실행한다.
 * Riot은 @MockitoBean 가짜(실제 호출 없음), 대기는 실제로 하지 않고 기록만 한다.
 */
@SpringBootTest
@Transactional
class RiotIdSyncSchedulerTest {

    private static final Duration DELAY = Duration.ofMillis(1300);

    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeagueService leagueService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private final List<Duration> sleeps = new ArrayList<>();
    private RiotIdSyncScheduler scheduler;
    private User owner;
    private League league;

    @BeforeEach
    void setUp() {
        scheduler = new RiotIdSyncScheduler(leaguePlayerRepository, playerRepository, riotApiClient,
                transactionManager, sleeps::add, DELAY);
        owner = userRepository.save(User.create("owner@example.com", "not-used-in-sync-test", "리그장"));
        Long leagueId = leagueService.createLeague(owner.getId(), new LeagueCreateRequest("우리 리그")).id();
        league = leagueRepository.findById(leagueId).orElseThrow();
    }

    /** 리그에 등록된 플레이어 */
    private Player registered(String puuid, String gameName, String tagLine) {
        Player player = playerRepository.save(Player.create(puuid, gameName, tagLine));
        leaguePlayerRepository.save(LeaguePlayer.of(league, player, owner));
        return player;
    }

    private void givenRiotId(String puuid, String gameName, String tagLine) {
        given(riotApiClient.getAccountByPuuid(puuid, RiotRetryPolicy.BACKGROUND))
                .willReturn(new RiotAccountResponse(puuid, gameName, tagLine));
    }

    private Player reload(Player player) {
        return playerRepository.findById(player.getId()).orElseThrow();
    }

    @Test
    @DisplayName("Riot ID가 바뀐 사람만 갱신하고 같은 사람은 그대로 둔다. 사이마다 1.3초 쉰다 (T3-10 완료 조건)")
    void updatesOnlyChanged() {
        Player renamed = registered("puuid-1", "Hide on bush", "KR1");
        Player same = registered("puuid-2", "Chovy", "KR1");
        givenRiotId("puuid-1", "페이커", "KR1");
        givenRiotId("puuid-2", "Chovy", "KR1");

        RiotIdSyncSummary summary = scheduler.runOnce();

        assertThat(reload(renamed).getRiotId()).isEqualTo("페이커#KR1");
        assertThat(reload(renamed).getPuuid()).isEqualTo("puuid-1");
        assertThat(reload(same).getRiotId()).isEqualTo("Chovy#KR1");
        assertThat(summary.targets()).isEqualTo(2);
        assertThat(summary.changed()).isEqualTo(1);
        assertThat(summary.unchanged()).isEqualTo(1);
        assertThat(summary.failed()).isZero();
        assertThat(summary.stoppedEarly()).isFalse();
        assertThat(sleeps).containsExactly(DELAY);
        verify(riotApiClient, times(2)).getAccountByPuuid(anyString(), any());
    }

    @Test
    @DisplayName("대소문자만 바뀌어도 화면 표기가 달라지므로 갱신한다. 태그만 바뀐 경우도 갱신한다")
    void caseAndTagChanges() {
        Player caseOnly = registered("puuid-1", "faker", "kr1");
        Player tagOnly = registered("puuid-2", "Chovy", "KR1");
        givenRiotId("puuid-1", "Faker", "KR1");
        givenRiotId("puuid-2", "Chovy", "GEN");

        RiotIdSyncSummary summary = scheduler.runOnce();

        assertThat(reload(caseOnly).getRiotId()).isEqualTo("Faker#KR1");
        assertThat(reload(tagOnly).getRiotId()).isEqualTo("Chovy#GEN");
        assertThat(summary.changed()).isEqualTo(2);
    }

    @Test
    @DisplayName("한 명이 실패해도(Riot 오류, 계정 없음) 이름은 그대로 두고 다음 사람을 처리한다")
    void continuesAfterFailure() {
        Player error = registered("puuid-1", "Error", "KR1");
        Player gone = registered("puuid-2", "Gone", "KR1");
        Player renamed = registered("puuid-3", "Old", "KR1");
        given(riotApiClient.getAccountByPuuid("puuid-1", RiotRetryPolicy.BACKGROUND))
                .willThrow(new RiotApiException(ErrorCode.RIOT_API_ERROR));
        given(riotApiClient.getAccountByPuuid("puuid-2", RiotRetryPolicy.BACKGROUND))
                .willThrow(new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND));
        givenRiotId("puuid-3", "New", "KR1");

        RiotIdSyncSummary summary = scheduler.runOnce();

        assertThat(reload(error).getRiotId()).isEqualTo("Error#KR1");
        assertThat(reload(gone).getRiotId()).isEqualTo("Gone#KR1");
        assertThat(reload(renamed).getRiotId()).isEqualTo("New#KR1");
        assertThat(summary.failed()).isEqualTo(2);
        assertThat(summary.changed()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isFalse();
    }

    @Test
    @DisplayName("API 키가 거부되면 남은 사람은 부르지 않고 바로 멈춘다")
    void stopsWhenKeyInvalid() {
        registered("puuid-1", "First", "KR1");
        Player second = registered("puuid-2", "Second", "KR1");
        given(riotApiClient.getAccountByPuuid("puuid-1", RiotRetryPolicy.BACKGROUND))
                .willThrow(new RiotApiException(ErrorCode.RIOT_API_KEY_INVALID));

        RiotIdSyncSummary summary = scheduler.runOnce();

        verify(riotApiClient, never()).getAccountByPuuid("puuid-2", RiotRetryPolicy.BACKGROUND);
        assertThat(reload(second).getRiotId()).isEqualTo("Second#KR1");
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.stoppedEarly()).isTrue();
        assertThat(sleeps).isEmpty();
    }

    @Test
    @DisplayName("Riot 응답에 이름이 비어 있으면 빈 이름으로 덮어쓰지 않고 실패로 센다")
    void emptyNameKeepsOld() {
        Player blank = registered("puuid-1", "Keep", "KR1");
        Player nullTag = registered("puuid-2", "Keep2", "KR1");
        givenRiotId("puuid-1", " ", "KR1");
        givenRiotId("puuid-2", "Someone", null);

        RiotIdSyncSummary summary = scheduler.runOnce();

        assertThat(reload(blank).getRiotId()).isEqualTo("Keep#KR1");
        assertThat(reload(nullTag).getRiotId()).isEqualTo("Keep2#KR1");
        assertThat(summary.failed()).isEqualTo(2);
        assertThat(summary.changed()).isZero();
    }

    @Test
    @DisplayName("대상은 리그에 등록된 플레이어만이다. 두 리그에 있는 사람은 한 번만, 모든 리그에서 해제된 사람은 제외")
    void targetsRegisteredPlayersOnce() {
        Player both = registered("puuid-1", "Both", "KR1");
        Long otherLeagueId = leagueService.createLeague(owner.getId(), new LeagueCreateRequest("다른 리그")).id();
        leaguePlayerRepository.save(LeaguePlayer.of(leagueRepository.findById(otherLeagueId).orElseThrow(), both, owner));
        playerRepository.save(Player.create("puuid-2", "Unregistered", "KR1"));
        givenRiotId("puuid-1", "Both", "KR1");

        RiotIdSyncSummary summary = scheduler.runOnce();

        assertThat(summary.targets()).isEqualTo(1);
        verify(riotApiClient, times(1)).getAccountByPuuid("puuid-1", RiotRetryPolicy.BACKGROUND);
        verify(riotApiClient, never()).getAccountByPuuid("puuid-2", RiotRetryPolicy.BACKGROUND);
    }

    @Test
    @DisplayName("대기 중 종료 신호를 받으면 멈추고 인터럽트 표시를 다시 세운다")
    void stopsOnInterrupt() {
        registered("puuid-1", "First", "KR1");
        registered("puuid-2", "Second", "KR1");
        givenRiotId("puuid-1", "First", "KR1");
        RiotIdSyncScheduler interrupted = new RiotIdSyncScheduler(leaguePlayerRepository, playerRepository,
                riotApiClient, transactionManager, duration -> {
                    throw new InterruptedException();
                }, DELAY);

        try {
            RiotIdSyncSummary summary = interrupted.runOnce();

            assertThat(summary.stoppedEarly()).isTrue();
            assertThat(summary.unchanged()).isEqualTo(1);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            verify(riotApiClient, never()).getAccountByPuuid("puuid-2", RiotRetryPolicy.BACKGROUND);
        } finally {
            Thread.interrupted(); // 다음 테스트에 영향이 없게 표시를 지운다
        }
    }
}
