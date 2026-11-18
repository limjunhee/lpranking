package io.github.limjunhee.lpranking.player.service;

import org.springframework.stereotype.Component;

import io.github.limjunhee.lpranking.player.entity.Division;
import io.github.limjunhee.lpranking.player.entity.Tier;

/**
 * 랭크(티어·디비전·LP)를 하나의 절대 점수로 바꾼다 (명세 §7.1).
 *
 * LP만으로는 승급·강등 전후를 비교할 수 없다. 골드 1 99LP → 플래티넘 4 0LP는 LP가 99에서 0으로 줄지만
 * 실제로는 한 단계 오른 것이다. 절대 점수로 바꾸면 1599 → 1600으로 1점 오른 것이 되어,
 * 주간 랭킹(T3-1)의 "이번 주 상승량"을 점수 차이로 계산할 수 있다.
 *
 * - 디비전 있는 티어(아이언~다이아): 티어 순번 × 400 + 디비전 점수(IV=0 … I=300) + LP
 * - 마스터 이상: 2800 + LP. 마스터·그랜드마스터·챌린저는 LP가 이어지므로 티어와 상관없이 LP만 더한다
 *   (2800 = 다이아몬드 다음 칸의 시작 점수 = 마스터 순번 7 × 400)
 *
 * 상태가 없는 순수 계산이지만, 수집기(T2-2)·랭킹 서비스(T3-1)에 주입해서 쓰기 편하게 Spring 빈으로 둔다.
 */
@Component
public class ScoreCalculator {

    /** 한 티어의 점수 폭: 디비전 4단계 × 100점 */
    static final int POINTS_PER_TIER = 400;

    /** 마스터 0LP의 점수 = 다이아몬드 1 99LP(2799) 다음 점수 */
    static final int MASTER_BASE_SCORE = Tier.MASTER.ordinal() * POINTS_PER_TIER;

    /**
     * @param tier     티어 (필수)
     * @param division 디비전. 다이아몬드 이하는 필수, 마스터 이상은 무시한다
     *                 (Riot은 마스터 이상에도 "I"를 주지만 의미가 없다, 명세 §6.6)
     * @param lp       리그 포인트 (0 이상)
     * @throws IllegalArgumentException 티어가 없거나, 디비전이 필요한데 없거나, LP가 음수일 때.
     *         사용자 입력이 아니라 Riot 응답이나 코드의 잘못이므로 BusinessException이 아닌 일반 예외로 던진다.
     *         잘못된 값이 점수로 조용히 저장되지 않게 하기 위해서다
     */
    public int calculate(Tier tier, Division division, int lp) {
        if (tier == null) {
            throw new IllegalArgumentException("티어가 없습니다.");
        }
        if (lp < 0) {
            throw new IllegalArgumentException("LP는 0 이상이어야 합니다: " + lp);
        }
        if (!tier.hasDivision()) {
            return MASTER_BASE_SCORE + lp;
        }
        if (division == null) {
            throw new IllegalArgumentException(tier + "는 디비전이 필요합니다.");
        }
        return tier.ordinal() * POINTS_PER_TIER + division.getScore() + lp;
    }
}
