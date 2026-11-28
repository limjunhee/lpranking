package io.github.limjunhee.lpranking.ranking.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 주 결과 확정 스케줄러 (T4-13).
 * - 매주 월요일 00:05(한국 시간)에 지난주를 확정한다. 00:00 정각이 아니라 5분 뒤인 이유: 일요일 밤 마지막 게임이
 *   다음 수집(5분 간격)에 잡히길 조금이라도 기다린다. 다만 확정은 "월요일 00:00 이전 기록"만 쓰므로 결과의 기준은 같다
 * - 서버가 켜질 때도 한 번 돌아 빠진 주를 채운다(서버를 멈춰 둔 기간, 배포 직후 지난 주들)
 * - lpranking.weekly-result.enabled=true일 때만 빈이 생긴다(테스트에서는 끔, 서비스를 직접 부른다)
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "lpranking.weekly-result.enabled", havingValue = "true")
public class WeeklyResultScheduler {

    private final WeeklyResultService weeklyResultService;

    public WeeklyResultScheduler(WeeklyResultService weeklyResultService) {
        this.weeklyResultService = weeklyResultService;
    }

    @Scheduled(cron = "${lpranking.weekly-result.cron}", zone = "Asia/Seoul")
    public void finalizeLastWeek() {
        run("매주");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void finalizeMissedWeeksOnStartup() {
        run("서버 시작");
    }

    private void run(String trigger) {
        try {
            int count = weeklyResultService.finalizeMissingWeeks();
            log.info("주 결과 확정({}): 새로 확정한 주 {}개", trigger, count);
        } catch (RuntimeException e) {
            // 확정이 실패해도 서버는 계속 돈다. 다음 월요일이나 다음 서버 시작 때 빠진 주를 다시 채운다
            log.error("주 결과 확정({}) 실패", trigger, e);
        }
    }
}
