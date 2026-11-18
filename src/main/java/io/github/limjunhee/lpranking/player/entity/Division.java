package io.github.limjunhee.lpranking.player.entity;

import lombok.Getter;

/**
 * 티어 안의 단계 (명세 §6.7). IV가 가장 낮고 I이 가장 높다.
 * 이름은 Riot API의 rank 값("IV", "III", "II", "I")과 같다.
 *
 * score: 티어 안에서의 기본 점수. 한 단계에 LP가 0~99라서 단계마다 100점씩 차이가 난다.
 */
@Getter
public enum Division {
    IV(0), III(100), II(200), I(300);

    private final int score;

    Division(int score) {
        this.score = score;
    }
}
