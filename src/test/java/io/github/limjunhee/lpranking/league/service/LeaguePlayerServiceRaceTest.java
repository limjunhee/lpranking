package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerRegisterRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueUserRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 거의 동시에 등록할 때의 처리 테스트 (T1-6). 실제 동시 요청은 재현하기 어려워서 저장소를 Mockito 가짜 객체로 바꿨다.
 *
 * 상황: 처음 보는 플레이어를 두 리그에서 거의 동시에 등록하면, 둘 다 "Player 없음"을 보고 INSERT 해서
 * 늦은 쪽이 players.puuid UNIQUE에 걸린다. 서비스는 저장 단계를 한 번 더 시도하고,
 * 그때는 먼저 저장된 Player를 찾아 재사용해야 한다.
 * TransactionTemplate은 가짜 트랜잭션 관리자 위에서 돌아서, DB 없이 재시도 흐름만 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class LeaguePlayerServiceRaceTest {

    private static final Long USER_ID = 1L;
    private static final Long LEAGUE_ID = 10L;
    private static final String PUUID = "puuid-faker";

    @Mock
    private LeagueRepository leagueRepository;
    @Mock
    private LeagueUserRepository leagueUserRepository;
    @Mock
    private LeaguePlayerRepository leaguePlayerRepository;
    @Mock
    private PlayerRepository playerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RiotApiClient riotApiClient;
    @Mock
    private PlatformTransactionManager transactionManager;

    private LeaguePlayerService leaguePlayerService;
    private final LeaguePlayerRegisterRequest request = new LeaguePlayerRegisterRequest("Hide on bush", "KR1");

    @BeforeEach
    void setUp() {
        leaguePlayerService = new LeaguePlayerService(leagueRepository, leagueUserRepository, leaguePlayerRepository,
                playerRepository, userRepository, riotApiClient,
                new RegisterRateLimiter(Clock.systemUTC(), 5, 60), transactionManager, 20);

        User owner = User.create("owner@example.com", "hashed", "리그장");
        given(userRepository.existsById(USER_ID)).willReturn(true);
        given(leagueRepository.findById(LEAGUE_ID)).willReturn(Optional.of(League.create("우리 리그", "K7Q2M9XA", owner)));
        given(leagueUserRepository.existsByLeagueIdAndUserId(LEAGUE_ID, USER_ID)).willReturn(true);
        given(leaguePlayerRepository.countByLeagueId(LEAGUE_ID)).willReturn(0L);
        given(riotApiClient.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST))
                .willReturn(new RiotAccountResponse(PUUID, "Hide on bush", "KR1"));
    }

    @Test
    @DisplayName("Player 저장이 UNIQUE에 걸리면 한 번 더 시도해서, 먼저 저장된 Player를 재사용해 등록한다")
    void retryReusesPlayerSavedByOtherRequest() {
        Player savedByOtherRequest = Player.create(PUUID, "Hide on bush", "KR1");
        ReflectionTestUtils.setField(savedByOtherRequest, "id", 100L);
        // 첫 시도: 아직 없음 → INSERT가 UNIQUE에 걸림. 두 번째 시도: 다른 요청이 저장한 Player가 보임
        given(playerRepository.findByPuuid(PUUID))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(savedByOtherRequest));
        given(playerRepository.saveAndFlush(any(Player.class)))
                .willThrow(new DataIntegrityViolationException("Duplicate entry for key 'uk_players_puuid'"));
        given(leaguePlayerRepository.existsByLeagueIdAndPlayerId(LEAGUE_ID, 100L)).willReturn(false);
        given(userRepository.getReferenceById(USER_ID)).willReturn(User.create("member@example.com", "hashed", "멤버"));

        LeaguePlayerResponse response = leaguePlayerService.registerPlayer(USER_ID, LEAGUE_ID, request);

        assertThat(response.playerId()).isEqualTo(100L);
        assertThat(response.riotId()).isEqualTo("Hide on bush#KR1");
        verify(leaguePlayerRepository).saveAndFlush(any(LeaguePlayer.class));
        // Riot은 한 번만 부른다 (저장 단계만 다시 시도)
        verify(riotApiClient, times(1)).getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);
    }

    @Test
    @DisplayName("다시 시도해도 UNIQUE에 걸리면 500이 아니라 PLAYER_ALREADY_REGISTERED")
    void failsAfterMaxAttempts() {
        given(playerRepository.findByPuuid(PUUID)).willReturn(Optional.empty());
        given(playerRepository.saveAndFlush(any(Player.class)))
                .willThrow(new DataIntegrityViolationException("Duplicate entry for key 'uk_players_puuid'"));

        assertThatThrownBy(() -> leaguePlayerService.registerPlayer(USER_ID, LEAGUE_ID, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_ALREADY_REGISTERED);
        verify(playerRepository, times(LeaguePlayerService.MAX_SAVE_ATTEMPTS)).saveAndFlush(any(Player.class));
    }
}
