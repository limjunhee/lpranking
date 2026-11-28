package io.github.limjunhee.lpranking.collector;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.util.Sleeper;
import io.github.limjunhee.lpranking.league.repository.LeaguePlayerRepository;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import lombok.extern.slf4j.Slf4j;

/**
 * 랭크 수집 스케줄러 (명세 §7.3). 리그에 등록된 플레이어 전원을 한 바퀴씩 수집한다.
 *
 * - lpranking.collector.enabled=true일 때만 이 빈이 만들어진다(@ConditionalOnProperty).
 *   꺼져 있으면 @Scheduled 메서드 자체가 없어서 5분마다 깨어나지도 않는다. 테스트·개발 중에는 꺼 둔다.
 * - fixedDelay: 앞 바퀴가 "끝나고 나서" interval-ms(기본 5분, T4-8) 뒤에 다음 바퀴를 시작한다. 두 바퀴가 겹쳐 Riot 호출 한도를
 *   나눠 쓰는 일이 없다 (fixedRate는 시작 시각 기준이라 앞 바퀴가 길어지면 겹칠 수 있다).
 *   initialDelay가 없으므로 서버를 켜자마자 첫 바퀴를 돈다.
 * - 플레이어 사이에 request-delay-ms(1.3초)씩 쉰다. 1.3초 간격이면 2분에 약 92회로 Riot 한도(2분당 100회) 안이다.
 * - 한 명이 실패해도 로그만 남기고 다음 사람으로 넘어간다. 단, Riot이 API 키를 거부하면(키 만료 등)
 *   남은 사람도 모두 같은 이유로 실패하므로 그 바퀴를 바로 멈춘다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "lpranking.collector.enabled", havingValue = "true")
public class RankCollectScheduler {

    private final LeaguePlayerRepository leaguePlayerRepository;
    private final RankCollectService rankCollectService;
    private final Sleeper sleeper;
    private final Duration requestDelay;

    @Autowired
    public RankCollectScheduler(
            LeaguePlayerRepository leaguePlayerRepository,
            RankCollectService rankCollectService,
            @Value("${lpranking.collector.request-delay-ms}") long requestDelayMs) {
        this(leaguePlayerRepository, rankCollectService, Sleeper.threadSleep(), Duration.ofMillis(requestDelayMs));
    }

    /** 테스트용: 실제로 기다리지 않는 Sleeper를 넣을 수 있다 */
    RankCollectScheduler(LeaguePlayerRepository leaguePlayerRepository, RankCollectService rankCollectService,
            Sleeper sleeper, Duration requestDelay) {
        this.leaguePlayerRepository = leaguePlayerRepository;
        this.rankCollectService = rankCollectService;
        this.sleeper = sleeper;
        this.requestDelay = requestDelay;
    }

    @Scheduled(fixedDelayString = "${lpranking.collector.interval-ms}")
    public void collectAll() {
        runOnce();
    }

    /** 한 바퀴 수집. 스케줄과 떼어 두어 테스트에서 바로 부를 수 있게 했다 */
    RankCollectRoundSummary runOnce() {
        long startNanos = System.nanoTime();
        List<Long> playerIds = leaguePlayerRepository.findDistinctPlayerIds();
        int saved = 0;
        int unchanged = 0;
        int unranked = 0;
        int failed = 0;
        boolean stoppedEarly = false;

        for (int i = 0; i < playerIds.size(); i++) {
            Long playerId = playerIds.get(i);
            if (i > 0 && !pause()) {
                stoppedEarly = true;
                break;
            }
            try {
                switch (rankCollectService.collect(playerId)) {
                    case SAVED -> saved++;
                    case UNCHANGED -> unchanged++;
                    case UNRANKED -> unranked++;
                }
            } catch (RiotApiException e) {
                if (e.getErrorCode() == ErrorCode.RIOT_API_KEY_INVALID) {
                    // 키가 거부되면 남은 사람도 모두 실패한다. 호출 한도만 쓰지 않게 이번 바퀴를 멈춘다
                    log.error("Riot API 키가 거부되어 이번 수집을 멈춤 (플레이어 {}에서, 남은 {}명). RIOT_API_KEY를 확인할 것",
                            playerId, playerIds.size() - i - 1);
                    failed++;
                    stoppedEarly = true;
                    break;
                }
                failed++;
                log.warn("플레이어 {} 수집 실패 ({}), 다음 플레이어로 진행", playerId, e.getErrorCode());
            } catch (Exception e) {
                // 모르는 티어 값 등 예상 못 한 실패도 전체 수집을 멈추지 않는다 (명세 §7.3)
                failed++;
                log.warn("플레이어 {} 수집 실패, 다음 플레이어로 진행", playerId, e);
            }
        }

        RankCollectRoundSummary summary = new RankCollectRoundSummary(playerIds.size(), saved, unchanged, unranked,
                failed, stoppedEarly, Duration.ofNanos(System.nanoTime() - startNanos));
        log.info("랭크 수집 완료: 대상 {}명, 저장 {}, 변화 없음 {}, 배치 전 {}, 실패 {}{}, {}초",
                summary.targets(), summary.saved(), summary.unchanged(), summary.unranked(), summary.failed(),
                summary.stoppedEarly() ? " (중간에 멈춤)" : "", summary.elapsed().toSeconds());
        return summary;
    }

    /**
     * 다음 플레이어 전에 쉰다. 앱 종료 등으로 인터럽트가 오면 인터럽트 표시를 다시 세우고 false (바퀴를 멈춘다).
     * 인터럽트 신호를 삼키지 않는 것은 Java 관례다 (RiotApiClient와 같은 처리).
     */
    private boolean pause() {
        try {
            sleeper.sleep(requestDelay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("수집 대기 중 종료 신호를 받아 이번 수집을 멈춤");
            return false;
        }
    }
}
