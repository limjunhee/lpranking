package io.github.limjunhee.lpranking.league.dto;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 리그 생성 요청 (명세 §8.2). 이름 1~30자.
 * @NotBlank가 빈 값과 공백만 있는 값을 막으므로, 최소 1자 조건은 따로 쓰지 않는다.
 * rankingMode·visibility(T4-4)·joinPolicy(T4-6)는 보내지 않으면 기본값(주간 상승량, 비공개, 바로 참가)이다. 예전 모양의 요청도 그대로 동작한다.
 */
public record LeagueCreateRequest(

        @NotBlank(message = "리그 이름을 입력해 주세요.")
        @Size(max = 30, message = "리그 이름은 30자 이하여야 합니다.")
        String name,

        RankingMode rankingMode,

        LeagueVisibility visibility,

        JoinPolicy joinPolicy
) {

    /** 이름만 주는 경우(기본 설정) */
    public LeagueCreateRequest(String name) {
        this(name, null, null, null);
    }

    /** 참가 방식은 기본값(바로 참가) */
    public LeagueCreateRequest(String name, RankingMode rankingMode, LeagueVisibility visibility) {
        this(name, rankingMode, visibility, null);
    }

    public RankingMode rankingModeOrDefault() {
        return rankingMode != null ? rankingMode : RankingMode.WEEKLY_GAIN;
    }

    public LeagueVisibility visibilityOrDefault() {
        return visibility != null ? visibility : LeagueVisibility.PRIVATE;
    }

    public JoinPolicy joinPolicyOrDefault() {
        return joinPolicy != null ? joinPolicy : JoinPolicy.OPEN;
    }
}
