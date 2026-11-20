package io.github.limjunhee.lpranking.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @Scheduled 메서드를 실행하게 한다 (명세 §2 "Scheduling", §7.3 수집기).
 * 메인 클래스가 아니라 별도 설정에 둔 이유는 JpaAuditingConfig와 같다: 슬라이스 테스트에 영향을 주지 않게.
 *
 * 스케줄링 자체는 항상 켜 두고, 수집기를 실제로 돌릴지는 RankCollectScheduler의
 * lpranking.collector.enabled 조건이 정한다 (꺼져 있으면 @Scheduled 메서드를 가진 빈이 아예 없다).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
