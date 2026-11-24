package io.github.limjunhee.lpranking.league.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 리그에 플레이어(Riot ID) 등록·해제 (명세 §8.3).
 *
 * 등록 순서: ① Riot 호출 전 검사(리그 있음, 멤버임, 20명 미만) → ② Riot으로 PUUID 조회 → ③ 트랜잭션 안에서 저장.
 * - 어차피 거절될 요청에 Riot 호출 한도(2분당 100회)를 쓰지 않으려고 ①을 먼저 한다.
 *   "이미 등록됐나"는 PUUID를 알아야 확인할 수 있어서 ③에서 한다.
 * - Riot 호출은 트랜잭션 밖에서 한다. 재시도와 대기(최대 5초) 동안 DB 연결을 붙잡고 있지 않게 하기 위해서다.
 *   그래서 클래스 전체에 @Transactional을 붙이지 않고, 저장 단계만 TransactionTemplate으로 묶는다.
 */
@Service
public class LeaguePlayerService {

    /**
     * 저장 단계 최대 시도 횟수.
     * 처음 보는 플레이어를 두 리그에서 거의 동시에 등록하면, 늦은 쪽이 players.puuid UNIQUE에 걸린다.
     * 그때 한 번 더 시도하면 먼저 저장된 Player를 찾아 재사용하므로 정상 등록된다.
     */
    static final int MAX_SAVE_ATTEMPTS = 2;

    private final LeagueRepository leagueRepository;
    private final LeagueUserRepository leagueUserRepository;
    private final LeaguePlayerRepository leaguePlayerRepository;
    private final PlayerRepository playerRepository;
    private final UserRepository userRepository;
    private final RiotApiClient riotApiClient;
    private final RegisterRateLimiter registerRateLimiter;
    private final TransactionTemplate transactionTemplate;
    private final int maxPlayers;

    public LeaguePlayerService(
            LeagueRepository leagueRepository,
            LeagueUserRepository leagueUserRepository,
            LeaguePlayerRepository leaguePlayerRepository,
            PlayerRepository playerRepository,
            UserRepository userRepository,
            RiotApiClient riotApiClient,
            RegisterRateLimiter registerRateLimiter,
            PlatformTransactionManager transactionManager,
            @Value("${lpranking.league.max-players}") int maxPlayers) {
        this.leagueRepository = leagueRepository;
        this.leagueUserRepository = leagueUserRepository;
        this.leaguePlayerRepository = leaguePlayerRepository;
        this.playerRepository = playerRepository;
        this.userRepository = userRepository;
        this.riotApiClient = riotApiClient;
        this.registerRateLimiter = registerRateLimiter;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.maxPlayers = maxPlayers;
    }

    /**
     * Riot ID 등록. 리그 멤버면 누구나 할 수 있다.
     * 에러: 리그 없음 404, 멤버 아님 403, 20명 초과 400, 등록 요청이 너무 많음 429(T4-2),
     * Riot 계정 없음 404, 이미 등록 409, Riot 호출 한도 503.
     */
    public LeaguePlayerResponse registerPlayer(Long userId, Long leagueId, LeaguePlayerRegisterRequest request) {
        // ① Riot 호출 전 검사 (트랜잭션 없이 저장소를 바로 부른다. 각 조회는 저장소가 자체 트랜잭션으로 처리)
        if (!userRepository.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        findLeague(leagueId);
        if (!leagueUserRepository.existsByLeagueIdAndUserId(leagueId, userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_MEMBER);
        }
        checkPlayerLimit(leagueId);

        // ①-2 사용자별 호출 횟수 제한 (T4-2). ①에서 거절된 요청은 Riot을 부르지 않으므로 세지 않고,
        // 여기를 지나면 Riot을 실제로 부르므로 결과(없는 계정 404, 이미 등록 409 등)와 관계없이 한 번으로 센다
        registerRateLimiter.acquire(userId);

        // ② Riot으로 PUUID 조회. 사용자가 기다리는 요청이라 USER_REQUEST(재시도 1회, 대기 5초까지)
        RiotAccountResponse account = riotApiClient.getAccountByRiotId(
                request.gameName().strip(), request.tagLine().strip(), RiotRetryPolicy.USER_REQUEST);
        if (account == null || account.puuid() == null) {
            throw new RiotApiException(ErrorCode.RIOT_API_ERROR);
        }
        // 표시용 이름은 사용자 입력이 아니라 Riot이 돌려준 정확한 표기를 쓴다 (예: "hide on bush" → "Hide on bush")
        String gameName = account.gameName() != null ? account.gameName() : request.gameName().strip();
        String tagLine = account.tagLine() != null ? account.tagLine() : request.tagLine().strip();

        // ③ 저장. UNIQUE 위반이면 한 번 더 시도한다 (MAX_SAVE_ATTEMPTS 설명 참고)
        for (int attempt = 1; ; attempt++) {
            try {
                return transactionTemplate.execute(
                        status -> saveLeaguePlayer(userId, leagueId, account.puuid(), gameName, tagLine));
            } catch (DataIntegrityViolationException e) {
                if (attempt >= MAX_SAVE_ATTEMPTS) {
                    // 다시 시도해도 걸렸다면, 같은 플레이어를 같은 리그에 거의 동시에 등록한 경우다
                    throw new BusinessException(ErrorCode.PLAYER_ALREADY_REGISTERED);
                }
            }
        }
    }

    /**
     * 트랜잭션 안에서 실행된다. 같은 PUUID의 Player가 있으면 재사용(이름이 바뀌었으면 갱신), 없으면 새로 만든다.
     * Riot을 부르는 동안 다른 사람이 등록했을 수 있어서 20명 제한을 여기서 한 번 더 확인한다.
     */
    private LeaguePlayerResponse saveLeaguePlayer(Long userId, Long leagueId, String puuid, String gameName, String tagLine) {
        League league = findLeague(leagueId);
        checkPlayerLimit(leagueId);

        Player player = playerRepository.findByPuuid(puuid)
                .map(existing -> {
                    // 값이 같으면 JPA 변경 감지가 UPDATE를 보내지 않는다
                    existing.updateRiotId(gameName, tagLine);
                    return existing;
                })
                // saveAndFlush: INSERT를 바로 실행해서, UNIQUE 위반을 이 시도 안에서 확인할 수 있게 한다
                .orElseGet(() -> playerRepository.saveAndFlush(Player.create(puuid, gameName, tagLine)));

        if (leaguePlayerRepository.existsByLeagueIdAndPlayerId(leagueId, player.getId())) {
            throw new BusinessException(ErrorCode.PLAYER_ALREADY_REGISTERED);
        }
        // getReferenceById: 회원은 ①에서 확인했으므로 SELECT 없이 id만 가진 참조로 등록자를 넣는다
        leaguePlayerRepository.saveAndFlush(LeaguePlayer.of(league, player, userRepository.getReferenceById(userId)));

        return new LeaguePlayerResponse(player.getId(), player.getRiotId());
    }

    /**
     * 등록 해제. 리그장만 할 수 있고, league_players만 지운다 (명세 §8.3).
     * Player와 랭크 기록은 다른 리그에서 쓸 수 있으므로 남긴다.
     */
    @Transactional
    public void removePlayer(Long userId, Long leagueId, Long playerId) {
        League league = findLeague(leagueId);
        if (!league.isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.NOT_LEAGUE_OWNER);
        }
        LeaguePlayer leaguePlayer = leaguePlayerRepository.findByLeagueIdAndPlayerId(leagueId, playerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PLAYER_NOT_IN_LEAGUE));
        leaguePlayerRepository.delete(leaguePlayer);
    }

    /** 이미 20명이면 더 등록할 수 없다 ("20명 초과" 거부, 명세 §8.3). 20은 lpranking.league.max-players 설정 */
    private void checkPlayerLimit(Long leagueId) {
        if (leaguePlayerRepository.countByLeagueId(leagueId) >= maxPlayers) {
            throw new BusinessException(ErrorCode.LEAGUE_PLAYER_LIMIT_EXCEEDED);
        }
    }

    private League findLeague(Long leagueId) {
        return leagueRepository.findById(leagueId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LEAGUE_NOT_FOUND));
    }
}
