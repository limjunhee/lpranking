package io.github.limjunhee.lpranking.global.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * "지금 시각"을 알려 주는 Clock (T3-1). 주간 랭킹의 주 시작(이번 주 월요일 00:00, 명세 §7.2)을 계산할 때 쓴다.
 * LocalDateTime.now() 대신 빈으로 주입받으면, 테스트에서 "지금은 수요일 낮"처럼 시각을 고정할 수 있다.
 * 시간대는 한국(Asia/Seoul)으로 고정한다 (LprankingApplication의 기본 시간대 고정과 같은 이유: 서버 OS 시간대와 관계없이).
 */
@Configuration
public class ClockConfig {

    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(SEOUL);
    }
}
