package io.github.limjunhee.lpranking.collector;

import java.time.Duration;

/**
 * 수집 한 바퀴의 결과 요약. 바퀴가 끝날 때 info 로그 한 줄로 남기고, 테스트에서 결과를 확인할 때 쓴다.
 *
 * @param targets            이번 바퀴의 수집 대상 수
 * @param saved              새 스냅샷을 저장한 수
 * @param unchanged          값이 같아서 저장하지 않은 수
 * @param unranked           솔로랭크 기록이 없는(배치 전) 수
 * @param failed             예외가 나서 건너뛴 수
 * @param stoppedEarly       키 만료·종료 신호로 바퀴를 중간에 멈췄는지
 * @param elapsed            걸린 시간
 */
public record RankCollectRoundSummary(
        int targets,
        int saved,
        int unchanged,
        int unranked,
        int failed,
        boolean stoppedEarly,
        Duration elapsed
) {
}
