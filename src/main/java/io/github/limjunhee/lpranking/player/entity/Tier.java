package io.github.limjunhee.lpranking.player.entity;

/**
 * 솔로랭크 티어 (명세 §6.7). 선언 순서가 곧 높낮이 순서다.
 * ScoreCalculator가 ordinal()(선언 순번, IRON = 0)로 점수를 계산하므로 순서를 바꾸면 안 된다.
 * 순서는 ScoreCalculatorTest가 점수로 고정해 둔다.
 *
 * - IRON ~ DIAMOND: 디비전(IV ~ I)이 있다
 * - MASTER ~ CHALLENGER: 디비전이 없고 LP가 계속 이어진다
 */
public enum Tier {
    IRON, BRONZE, SILVER, GOLD, PLATINUM, EMERALD, DIAMOND,
    MASTER, GRANDMASTER, CHALLENGER;

    /** 디비전이 있는 티어인지 (다이아몬드 이하) */
    public boolean hasDivision() {
        return compareTo(DIAMOND) <= 0;
    }
}
