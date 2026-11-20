package io.github.limjunhee.lpranking.collector;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.util.Sleeper;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import lombok.extern.slf4j.Slf4j;

/**
 * PUUID 재조회 (명세 §7.5). API 키를 바꾼 뒤(개발 키 → 개인 키) 한 번만 켜고 실행하는 관리용 기능이다.
 *
 * PUUID는 API 키(앱)마다 다르게 암호화되어 나온다. 키를 바꾸면 저장된 PUUID가 새 키에서 통하지 않아
 * 수집기의 랭크 조회가 모두 실패한다. 그래서 저장해 둔 gameName#tagLine으로 다시 조회해 새 PUUID로 바꾼다.
 *
 * - lpranking.puuid-refresh-on-startup=true(환경 변수 PUUID_REFRESH_ON_STARTUP)일 때만 빈을 만들고,
 *   앱 시작이 끝나면 한 번 실행한다(ApplicationRunner). 끝나면 사람이 다시 false로 되돌린다.
 * - 모든 플레이어가 대상이다(리그에서 해제된 플레이어도, 다시 등록될 때 PUUID가 맞도록).
 * - 수집기와 같은 규칙: Riot 호출(BACKGROUND)은 트랜잭션 밖, 플레이어마다 따로 저장, 사이마다 1.3초 대기,
 *   한 명 실패해도 다음 진행, API 키가 거부되면 바로 멈춤.
 * - 새 PUUID가 이미 다른 플레이어 행에 있으면(같은 계정을 새 키로 이미 등록한 경우) 두 행을 합치지 않고 건너뛴다.
 *   키를 바꾸자마자 바로 실행하면 거의 생기지 않는다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "lpranking.puuid-refresh-on-startup", havingValue = "true")
public class PuuidRefreshRunner implements ApplicationRunner {

    private enum Outcome { UPDATED, UNCHANGED, CONFLICT }

    private final PlayerRepository playerRepository;
    private final RiotApiClient riotApiClient;
    private final TransactionTemplate transactionTemplate;
    private final Sleeper sleeper;
    private final Duration requestDelay;
    private final boolean collectorEnabled;

    @Autowired
    public PuuidRefreshRunner(
            PlayerRepository playerRepository,
            RiotApiClient riotApiClient,
            PlatformTransactionManager transactionManager,
            @Value("${lpranking.collector.request-delay-ms}") long requestDelayMs,
            @Value("${lpranking.collector.enabled}") boolean collectorEnabled) {
        this(playerRepository, riotApiClient, transactionManager, Sleeper.threadSleep(),
                Duration.ofMillis(requestDelayMs), collectorEnabled);
    }

    /** 테스트용: 실제로 기다리지 않는 Sleeper를 넣을 수 있다 */
    PuuidRefreshRunner(PlayerRepository playerRepository, RiotApiClient riotApiClient,
            PlatformTransactionManager transactionManager, Sleeper sleeper, Duration requestDelay,
            boolean collectorEnabled) {
        this.playerRepository = playerRepository;
        this.riotApiClient = riotApiClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.sleeper = sleeper;
        this.requestDelay = requestDelay;
        this.collectorEnabled = collectorEnabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        runOnce();
    }

    PuuidRefreshSummary runOnce() {
        long startNanos = System.nanoTime();
        List<Player> players = playerRepository.findAll(Sort.by("id"));
        log.info("PUUID 재조회 시작: 대상 {}명. 끝나면 PUUID_REFRESH_ON_STARTUP을 false로 되돌릴 것", players.size());
        if (collectorEnabled) {
            // 재조회 중에 수집기가 옛 PUUID로 조회하면 실패한다. 막지는 않고 알려만 준다
            log.warn("수집기가 켜져 있다(COLLECTOR_ENABLED=true). PUUID 재조회 중에는 수집기를 꺼 두는 것을 권장");
        }

        int updated = 0;
        int unchanged = 0;
        int conflicts = 0;
        int failed = 0;
        boolean stoppedEarly = false;

        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (i > 0 && !pause()) {
                stoppedEarly = true;
                break;
            }
            try {
                switch (refresh(player)) {
                    case UPDATED -> updated++;
                    case UNCHANGED -> unchanged++;
                    case CONFLICT -> conflicts++;
                }
            } catch (RiotApiException e) {
                if (e.getErrorCode() == ErrorCode.RIOT_API_KEY_INVALID) {
                    log.error("Riot API 키가 거부되어 PUUID 재조회를 멈춤 (플레이어 {}에서, 남은 {}명). RIOT_API_KEY를 확인할 것",
                            player.getId(), players.size() - i - 1);
                    failed++;
                    stoppedEarly = true;
                    break;
                }
                // RIOT_ACCOUNT_NOT_FOUND: 그사이 Riot ID를 바꾼 사람. 새 Riot ID로 다시 등록해야 한다
                failed++;
                log.warn("플레이어 {}({}) PUUID 재조회 실패 ({}), 다음 플레이어로 진행",
                        player.getId(), player.getRiotId(), e.getErrorCode());
            } catch (Exception e) {
                failed++;
                log.warn("플레이어 {}({}) PUUID 재조회 실패, 다음 플레이어로 진행", player.getId(), player.getRiotId(), e);
            }
        }

        PuuidRefreshSummary summary = new PuuidRefreshSummary(players.size(), updated, unchanged, conflicts, failed,
                stoppedEarly, Duration.ofNanos(System.nanoTime() - startNanos));
        log.info("PUUID 재조회 완료: 대상 {}명, 갱신 {}, 그대로 {}, 충돌로 건너뜀 {}, 실패 {}{}, {}초",
                summary.targets(), summary.updated(), summary.unchanged(), summary.conflicts(), summary.failed(),
                summary.stoppedEarly() ? " (중간에 멈춤)" : "", summary.elapsed().toSeconds());
        return summary;
    }

    /** 한 명 재조회: Riot 호출은 트랜잭션 밖, 저장만 트랜잭션 */
    private Outcome refresh(Player player) {
        RiotAccountResponse account = riotApiClient.getAccountByRiotId(
                player.getGameName(), player.getTagLine(), RiotRetryPolicy.BACKGROUND);
        if (account == null || account.puuid() == null) {
            throw new RiotApiException(ErrorCode.RIOT_API_ERROR);
        }
        String gameName = account.gameName() != null ? account.gameName() : player.getGameName();
        String tagLine = account.tagLine() != null ? account.tagLine() : player.getTagLine();

        try {
            return transactionTemplate.execute(status -> save(player.getId(), account.puuid(), gameName, tagLine));
        } catch (DataIntegrityViolationException e) {
            // 아래 확인과 저장 사이에 다른 요청이 같은 PUUID로 등록한 경우 (UNIQUE uk_players_puuid)
            log.warn("플레이어 {}의 새 PUUID가 이미 다른 플레이어 행에 있어 건너뜀", player.getId());
            return Outcome.CONFLICT;
        }
    }

    private Outcome save(Long playerId, String puuid, String gameName, String tagLine) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new IllegalArgumentException("플레이어가 없습니다: " + playerId));
        if (player.hasSameAccount(puuid, gameName, tagLine)) {
            return Outcome.UNCHANGED;
        }
        boolean takenByOther = playerRepository.findByPuuid(puuid)
                .filter(other -> !other.getId().equals(playerId))
                .isPresent();
        if (takenByOther) {
            log.warn("플레이어 {}의 새 PUUID가 이미 다른 플레이어 행에 있어 건너뜀 (같은 계정을 새 키로 이미 등록한 경우)", playerId);
            return Outcome.CONFLICT;
        }
        player.refreshPuuid(puuid, gameName, tagLine);
        // saveAndFlush: UPDATE를 바로 실행해서, 혹시 모를 UNIQUE 위반을 이 플레이어 처리 안에서 잡는다
        playerRepository.saveAndFlush(player);
        return Outcome.UPDATED;
    }

    private boolean pause() {
        try {
            sleeper.sleep(requestDelay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("PUUID 재조회 대기 중 종료 신호를 받아 멈춤");
            return false;
        }
    }
}
