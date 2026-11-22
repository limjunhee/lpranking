package io.github.limjunhee.lpranking.collector;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.util.Sleeper;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.player.entity.Player;
import io.github.limjunhee.lpranking.player.repository.PlayerRepository;
import io.github.limjunhee.lpranking.riot.client.RiotApiClient;
import io.github.limjunhee.lpranking.riot.client.RiotRetryPolicy;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import lombok.extern.slf4j.Slf4j;

/**
 * 닉네임(Riot ID) 동기화 (명세 §10 T3-10). 하루 한 번, 리그에 등록된 플레이어의 현재 Riot ID를 PUUID로 조회해
 * 바뀐 사람만 이름을 고친다.
 *
 * 왜 필요한가: 수집은 바뀌지 않는 PUUID로 하므로 닉네임을 바꿔도 랭크는 계속 맞게 쌓이지만, 표시 이름은 등록할 때의
 * 이름으로 남는다(트러블슈팅 T3-1 #1). 또 PUUID 재조회(§7.5)는 저장된 이름으로 계정을 찾으므로, 이름을 최신으로 맞춰 두면
 * API 키를 바꿀 때도 덜 실패한다.
 *
 * - 수집기와 같은 스위치(lpranking.collector.enabled, 환경 변수 COLLECTOR_ENABLED)가 true일 때만 빈을 만든다.
 * - 실행 시각: lpranking.riot-id-sync.cron (환경 변수 RIOT_ID_SYNC_CRON, 기본 매일 04:00 한국 시간).
 *   서버를 켤 때는 실행하지 않는다. 로컬에서 확인할 때는 RIOT_ID_SYNC_CRON을 몇 분 뒤 시각으로 바꿔 실행한다.
 * - 수집기와 동시에 돌지 않는다: Spring Boot의 기본 스케줄러는 실행 스레드가 하나라서(spring.task.scheduling.pool.size=1),
 *   10분 수집이 돌고 있으면 끝난 뒤에 실행된다. 그래서 Riot 호출 한도를 나눠 쓰지 않는다. 하루 호출 수 = 플레이어 수.
 * - 반복 규칙(명세 §3): 플레이어 사이 1.3초, 한 명 실패해도 다음 진행, API 키가 거부되면 바로 멈춤, 끝나면 요약 로그.
 * - Riot 호출(BACKGROUND)은 트랜잭션 밖, 이름 저장만 플레이어마다 짧은 트랜잭션.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "lpranking.collector.enabled", havingValue = "true")
public class RiotIdSyncScheduler {

    private enum Outcome { CHANGED, UNCHANGED, EMPTY_NAME }

    private final LeaguePlayerRepository leaguePlayerRepository;
    private final PlayerRepository playerRepository;
    private final RiotApiClient riotApiClient;
    private final TransactionTemplate transactionTemplate;
    private final Sleeper sleeper;
    private final Duration requestDelay;

    @Autowired
    public RiotIdSyncScheduler(
            LeaguePlayerRepository leaguePlayerRepository,
            PlayerRepository playerRepository,
            RiotApiClient riotApiClient,
            PlatformTransactionManager transactionManager,
            @Value("${lpranking.collector.request-delay-ms}") long requestDelayMs) {
        this(leaguePlayerRepository, playerRepository, riotApiClient, transactionManager, Sleeper.threadSleep(),
                Duration.ofMillis(requestDelayMs));
    }

    /** 테스트용: 실제로 기다리지 않는 Sleeper를 넣을 수 있다 */
    RiotIdSyncScheduler(LeaguePlayerRepository leaguePlayerRepository, PlayerRepository playerRepository,
            RiotApiClient riotApiClient, PlatformTransactionManager transactionManager, Sleeper sleeper,
            Duration requestDelay) {
        this.leaguePlayerRepository = leaguePlayerRepository;
        this.playerRepository = playerRepository;
        this.riotApiClient = riotApiClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.sleeper = sleeper;
        this.requestDelay = requestDelay;
    }

    @Scheduled(cron = "${lpranking.riot-id-sync.cron}", zone = "Asia/Seoul")
    public void syncAll() {
        runOnce();
    }

    /** 한 번 동기화. 스케줄과 떼어 두어 테스트에서 바로 부를 수 있게 했다 */
    RiotIdSyncSummary runOnce() {
        long startNanos = System.nanoTime();
        // 수집기와 같은 대상: 어떤 리그에든 등록된 플레이어, id 순서
        List<Long> playerIds = leaguePlayerRepository.findDistinctPlayerIds();
        int changed = 0;
        int unchanged = 0;
        int failed = 0;
        boolean stoppedEarly = false;

        for (int i = 0; i < playerIds.size(); i++) {
            Long playerId = playerIds.get(i);
            if (i > 0 && !pause()) {
                stoppedEarly = true;
                break;
            }
            try {
                switch (sync(playerId)) {
                    case CHANGED -> changed++;
                    case UNCHANGED -> unchanged++;
                    case EMPTY_NAME -> failed++;
                }
            } catch (RiotApiException e) {
                if (e.getErrorCode() == ErrorCode.RIOT_API_KEY_INVALID) {
                    log.error("Riot API 키가 거부되어 닉네임 동기화를 멈춤 (플레이어 {}에서, 남은 {}명). RIOT_API_KEY를 확인할 것",
                            playerId, playerIds.size() - i - 1);
                    failed++;
                    stoppedEarly = true;
                    break;
                }
                failed++;
                // PUUID는 키마다 달라서, 키를 바꾸고 PUUID 재조회를 안 했으면 여기서 실패한다
                log.warn("플레이어 {} 닉네임 동기화 실패 ({}), 이름은 그대로 두고 다음 플레이어로 진행. "
                        + "API 키를 바꿨다면 PUUID 재조회(PUUID_REFRESH_ON_STARTUP)가 필요할 수 있음", playerId, e.getErrorCode());
            } catch (Exception e) {
                failed++;
                log.warn("플레이어 {} 닉네임 동기화 실패, 이름은 그대로 두고 다음 플레이어로 진행", playerId, e);
            }
        }

        RiotIdSyncSummary summary = new RiotIdSyncSummary(playerIds.size(), changed, unchanged, failed, stoppedEarly,
                Duration.ofNanos(System.nanoTime() - startNanos));
        log.info("닉네임 동기화 완료: 대상 {}명, 변경 {}, 그대로 {}, 실패 {}{}, {}초",
                summary.targets(), summary.changed(), summary.unchanged(), summary.failed(),
                summary.stoppedEarly() ? " (중간에 멈춤)" : "", summary.elapsed().toSeconds());
        return summary;
    }

    /** 한 명 동기화: Riot 호출은 트랜잭션 밖, 이름 저장만 트랜잭션 */
    private Outcome sync(Long playerId) {
        String puuid = playerRepository.findById(playerId)
                .map(Player::getPuuid)
                .orElseThrow(() -> new IllegalArgumentException("플레이어가 없습니다: " + playerId));

        RiotAccountResponse account = riotApiClient.getAccountByPuuid(puuid, RiotRetryPolicy.BACKGROUND);
        if (account == null || isBlank(account.gameName()) || isBlank(account.tagLine())) {
            // 빈 이름으로 덮어쓰지 않는다
            log.warn("플레이어 {} 닉네임 동기화: Riot 응답에 Riot ID가 없어 이름을 그대로 둠", playerId);
            return Outcome.EMPTY_NAME;
        }
        return transactionTemplate.execute(status -> save(playerId, account.gameName(), account.tagLine()));
    }

    private Outcome save(Long playerId, String gameName, String tagLine) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new IllegalArgumentException("플레이어가 없습니다: " + playerId));
        // 대소문자까지 정확히 같아야 "그대로" (faker → Faker도 화면 표기가 바뀌므로 갱신)
        if (player.getGameName().equals(gameName) && player.getTagLine().equals(tagLine)) {
            return Outcome.UNCHANGED;
        }
        String before = player.getRiotId();
        // 트랜잭션이 끝날 때 변경 감지로 UPDATE가 나간다
        player.updateRiotId(gameName, tagLine);
        log.info("플레이어 {} Riot ID 변경: {} → {}", playerId, before, player.getRiotId());
        return Outcome.CHANGED;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean pause() {
        try {
            sleeper.sleep(requestDelay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("닉네임 동기화 대기 중 종료 신호를 받아 멈춤");
            return false;
        }
    }
}
