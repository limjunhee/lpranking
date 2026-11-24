package io.github.limjunhee.lpranking.league.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.league.dto.LeagueCreateRequest;
import io.github.limjunhee.lpranking.league.dto.LeagueJoinRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerRegisterRequest;
import io.github.limjunhee.lpranking.league.dto.LeaguePlayerResponse;
import io.github.limjunhee.lpranking.league.entity.League;
import io.github.limjunhee.lpranking.league.entity.LeaguePlayer;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.league.repository.LeagueRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 플레이어 등록·해제 서비스 테스트 (명세 §8.3). 테스트 DB를 실제로 쓰고, 테스트마다 롤백한다.
 * 실제 Riot API는 부르지 않는다 (명세 §0 규칙 7). @MockitoBean으로 RiotApiClient를 가짜 객체로 바꿔서,
 * "이 Riot ID를 물으면 이 PUUID를 돌려준다"를 테스트마다 정한다.
 */
@SpringBootTest
@Transactional
class LeaguePlayerServiceTest {

    private static final String FAKER_PUUID = "puuid-faker";

    @Autowired
    private LeaguePlayerService leaguePlayerService;
    @Autowired
    private LeagueService leagueService;
    @Autowired
    private LeagueRepository leagueRepository;
    @Autowired
    private LeaguePlayerRepository leaguePlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RiotApiClient riotApiClient;

    private User owner;
    private User member;
    private User outsider;
    private Long leagueId;

    @BeforeEach
    void setUp() {
        owner = saveUser("owner@example.com", "리그장");
        member = saveUser("member@example.com", "멤버");
        outsider = saveUser("outsider@example.com", "외부인");
        leagueId = createLeagueWithMember(owner, "우리 리그", member);
    }

    private User saveUser(String email, String nickname) {
        return userRepository.save(User.create(email, "not-used-in-league-test", nickname));
    }

    /** 리그를 만들고, 초대 코드로 memberToJoin을 참가시킨다 */
    private Long createLeagueWithMember(User leagueOwner, String name, User memberToJoin) {
        var created = leagueService.createLeague(leagueOwner.getId(), new LeagueCreateRequest(name));
        leagueService.joinLeague(memberToJoin.getId(), new LeagueJoinRequest(created.inviteCode()));
        return created.id();
    }

    /** Riot에 gameName#tagLine을 물으면 이 계정 정보를 돌려주게 한다 */
    private void givenRiotAccount(String gameName, String tagLine, RiotAccountResponse account) {
        given(riotApiClient.getAccountByRiotId(eq(gameName), eq(tagLine), any())).willReturn(account);
    }

    private LeaguePlayerResponse register(User user, Long targetLeagueId, String gameName, String tagLine) {
        return leaguePlayerService.registerPlayer(
                user.getId(), targetLeagueId, new LeaguePlayerRegisterRequest(gameName, tagLine));
    }

    /** Riot 없이 저장소로 바로 플레이어를 채운다 (20명 제한 준비용) */
    private void fillPlayersDirectly(Long targetLeagueId, int count) {
        League league = leagueRepository.findById(targetLeagueId).orElseThrow();
        for (int i = 1; i <= count; i++) {
            Player player = playerRepository.save(Player.create("puuid-filler-" + i, "채우기" + i, "KR1"));
            leaguePlayerRepository.save(LeaguePlayer.of(league, player, owner));
        }
    }

    // ===== 등록 =====

    @Test
    @DisplayName("멤버가 Riot ID를 등록하면 Player와 리그 등록 기록이 생기고, Riot이 돌려준 정확한 표기로 응답한다")
    void register_success() {
        givenRiotAccount("hide on bush", "kr1", new RiotAccountResponse(FAKER_PUUID, "Hide on bush", "KR1"));

        LeaguePlayerResponse response = register(member, leagueId, "  hide on bush ", " kr1 ");

        assertThat(response.riotId()).isEqualTo("Hide on bush#KR1");
        Player player = playerRepository.findByPuuid(FAKER_PUUID).orElseThrow();
        assertThat(player.getId()).isEqualTo(response.playerId());
        assertThat(player.getLastFetchedAt()).isNull();

        LeaguePlayer leaguePlayer = leaguePlayerRepository.findByLeagueIdAndPlayerId(leagueId, player.getId()).orElseThrow();
        assertThat(leaguePlayer.getAddedBy().getId()).isEqualTo(member.getId());
        assertThat(leaguePlayer.getAddedAt()).isNotNull();

        // 앞뒤 공백을 지운 값으로, 사용자 요청용 정책(USER_REQUEST)으로 Riot을 불렀는지
        verify(riotApiClient).getAccountByRiotId("hide on bush", "kr1", RiotRetryPolicy.USER_REQUEST);
    }

    @Test
    @DisplayName("같은 PUUID를 다른 리그에 등록하면 Player를 새로 만들지 않고 재사용한다 (T1-6 완료 조건)")
    void register_reusesSamePuuid() {
        Long otherLeagueId = createLeagueWithMember(outsider, "다른 리그", member);
        givenRiotAccount("Hide on bush", "KR1", new RiotAccountResponse(FAKER_PUUID, "Hide on bush", "KR1"));

        LeaguePlayerResponse first = register(member, leagueId, "Hide on bush", "KR1");
        LeaguePlayerResponse second = register(member, otherLeagueId, "Hide on bush", "KR1");

        assertThat(second.playerId()).isEqualTo(first.playerId());
        assertThat(playerRepository.count()).isEqualTo(1);
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(1);
        assertThat(leaguePlayerRepository.countByLeagueId(otherLeagueId)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 PUUID인데 Riot ID가 바뀌었으면 기존 Player의 이름을 갱신한다")
    void register_updatesChangedRiotId() {
        Long otherLeagueId = createLeagueWithMember(outsider, "다른 리그", member);
        givenRiotAccount("옛날이름", "KR1", new RiotAccountResponse(FAKER_PUUID, "옛날이름", "KR1"));
        givenRiotAccount("새이름", "KR2", new RiotAccountResponse(FAKER_PUUID, "새이름", "KR2"));

        LeaguePlayerResponse first = register(member, leagueId, "옛날이름", "KR1");
        LeaguePlayerResponse second = register(member, otherLeagueId, "새이름", "KR2");

        assertThat(second.playerId()).isEqualTo(first.playerId());
        assertThat(second.riotId()).isEqualTo("새이름#KR2");
        // 먼저 등록한 리그에서도 바뀐 이름으로 보인다 (Player는 하나이므로)
        assertThat(leagueService.getLeague(member.getId(), leagueId).players())
                .extracting(LeaguePlayerResponse::riotId)
                .containsExactly("새이름#KR2");
    }

    @Test
    @DisplayName("이미 이 리그에 등록된 플레이어면 PLAYER_ALREADY_REGISTERED")
    void register_alreadyRegistered() {
        givenRiotAccount("Hide on bush", "KR1", new RiotAccountResponse(FAKER_PUUID, "Hide on bush", "KR1"));
        register(member, leagueId, "Hide on bush", "KR1");

        assertThatThrownBy(() -> register(owner, leagueId, "Hide on bush", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_ALREADY_REGISTERED);
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(1);
    }

    @Test
    @DisplayName("20명까지는 등록되고, 21번째는 Riot을 부르지 않고 LEAGUE_PLAYER_LIMIT_EXCEEDED (T1-6 완료 조건)")
    void register_playerLimit() {
        fillPlayersDirectly(leagueId, 19);
        givenRiotAccount("스무번째", "KR1", new RiotAccountResponse("puuid-20", "스무번째", "KR1"));

        register(member, leagueId, "스무번째", "KR1");
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(20);

        assertThatThrownBy(() -> register(member, leagueId, "스물한번째", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_PLAYER_LIMIT_EXCEEDED);
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(20);
        // 어차피 거절될 요청에 Riot 호출 한도를 쓰지 않는다
        verify(riotApiClient, never()).getAccountByRiotId(eq("스물한번째"), anyString(), any());
    }

    @Test
    @DisplayName("리그 멤버가 아니면 NOT_LEAGUE_MEMBER, 없는 리그면 LEAGUE_NOT_FOUND. 둘 다 Riot을 부르지 않는다")
    void register_notMemberOrNoLeague() {
        assertThatThrownBy(() -> register(outsider, leagueId, "Hide on bush", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        assertThatThrownBy(() -> register(member, Long.MAX_VALUE, "Hide on bush", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LEAGUE_NOT_FOUND);

        verify(riotApiClient, never()).getAccountByRiotId(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Riot에 없는 계정이면 RIOT_ACCOUNT_NOT_FOUND가 그대로 나가고, 아무것도 저장하지 않는다")
    void register_riotAccountNotFound() {
        given(riotApiClient.getAccountByRiotId(anyString(), anyString(), any()))
                .willThrow(new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND));

        assertThatThrownBy(() -> register(member, leagueId, "없는사람", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RIOT_ACCOUNT_NOT_FOUND);
        assertThat(playerRepository.count()).isZero();
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isZero();
    }

    // ===== 사용자별 등록 호출 제한 (T4-2, 1분에 5번) =====

    /** 어떤 Riot ID를 물어도 그 이름으로 된 새 계정을 돌려주게 한다 */
    private void givenAnyRiotAccountExists() {
        given(riotApiClient.getAccountByRiotId(anyString(), anyString(), any()))
                .willAnswer(invocation -> new RiotAccountResponse(
                        "puuid-" + invocation.getArgument(0), invocation.getArgument(0), invocation.getArgument(1)));
    }

    @Test
    @DisplayName("같은 사용자의 6번째 등록은 REGISTER_RATE_LIMITED이고, Riot을 부르지 않는다 (Riot 호출은 5번)")
    void register_rateLimited_noRiotCall() {
        givenAnyRiotAccountExists();
        for (int i = 1; i <= 5; i++) {
            register(member, leagueId, "친구" + i, "KR1");
        }

        assertThatThrownBy(() -> register(member, leagueId, "친구6", "KR1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.REGISTER_RATE_LIMITED);

        verify(riotApiClient, times(5)).getAccountByRiotId(anyString(), anyString(), any());
        verify(riotApiClient, never()).getAccountByRiotId(eq("친구6"), anyString(), any());
        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(5);
    }

    @Test
    @DisplayName("Riot까지 간 실패(없는 계정)도 Riot 한도를 썼으므로 센다")
    void register_riotFailuresAlsoCount() {
        given(riotApiClient.getAccountByRiotId(anyString(), anyString(), any()))
                .willThrow(new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND));
        for (int i = 1; i <= 5; i++) {
            String name = "없는사람" + i;
            assertThatThrownBy(() -> register(member, leagueId, name, "KR1"))
                    .extracting("errorCode").isEqualTo(ErrorCode.RIOT_ACCOUNT_NOT_FOUND);
        }

        assertThatThrownBy(() -> register(member, leagueId, "없는사람6", "KR1"))
                .extracting("errorCode").isEqualTo(ErrorCode.REGISTER_RATE_LIMITED);
    }

    @Test
    @DisplayName("Riot 전에 거절된 요청(멤버 아님 403)은 세지 않는다: 6번 거절된 뒤 참가하면 바로 등록된다")
    void register_rejectedBeforeRiot_notCounted() {
        givenAnyRiotAccountExists();
        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> register(outsider, leagueId, "Hide on bush", "KR1"))
                    .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_MEMBER);
        }

        String inviteCode = leagueRepository.findById(leagueId).orElseThrow().getInviteCode();
        leagueService.joinLeague(outsider.getId(), new LeagueJoinRequest(inviteCode));

        assertThat(register(outsider, leagueId, "Hide on bush", "KR1").riotId()).isEqualTo("Hide on bush#KR1");
    }

    @Test
    @DisplayName("한 사람이 한도에 걸려도 다른 사람은 등록할 수 있다")
    void register_rateLimit_perUser() {
        givenAnyRiotAccountExists();
        for (int i = 1; i <= 5; i++) {
            register(member, leagueId, "친구" + i, "KR1");
        }
        assertThatThrownBy(() -> register(member, leagueId, "친구6", "KR1"))
                .extracting("errorCode").isEqualTo(ErrorCode.REGISTER_RATE_LIMITED);

        assertThat(register(owner, leagueId, "리그장친구", "KR1").riotId()).isEqualTo("리그장친구#KR1");
    }

    // ===== 등록 해제 =====

    @Test
    @DisplayName("리그장이 등록을 해제하면 리그 등록 기록만 지워지고, Player는 남는다")
    void remove_byOwner() {
        givenRiotAccount("Hide on bush", "KR1", new RiotAccountResponse(FAKER_PUUID, "Hide on bush", "KR1"));
        LeaguePlayerResponse registered = register(member, leagueId, "Hide on bush", "KR1");

        leaguePlayerService.removePlayer(owner.getId(), leagueId, registered.playerId());

        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isZero();
        assertThat(playerRepository.findById(registered.playerId())).isPresent();
    }

    @Test
    @DisplayName("리그장이 아니면 NOT_LEAGUE_OWNER, 이 리그에 없는 플레이어면 PLAYER_NOT_IN_LEAGUE")
    void remove_rejected() {
        givenRiotAccount("Hide on bush", "KR1", new RiotAccountResponse(FAKER_PUUID, "Hide on bush", "KR1"));
        LeaguePlayerResponse registered = register(member, leagueId, "Hide on bush", "KR1");

        // 등록한 사람이어도 리그장이 아니면 해제할 수 없다 (명세 §8.3 "리그장만 가능")
        assertThatThrownBy(() -> leaguePlayerService.removePlayer(member.getId(), leagueId, registered.playerId()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_LEAGUE_OWNER);
        assertThatThrownBy(() -> leaguePlayerService.removePlayer(owner.getId(), leagueId, Long.MAX_VALUE))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_NOT_IN_LEAGUE);

        assertThat(leaguePlayerRepository.countByLeagueId(leagueId)).isEqualTo(1);
    }
}
