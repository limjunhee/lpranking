package io.github.limjunhee.lpranking.league.dto;

import io.github.limjunhee.lpranking.league.entity.JoinPolicy;
import io.github.limjunhee.lpranking.league.entity.LeagueVisibility;
import io.github.limjunhee.lpranking.league.entity.RankingMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 리그 설정 변경 요청 (T4-4, PUT /api/leagues/{leagueId}/settings). 리그장만 할 수 있다.
 * 설정 창이 항상 세 값을 모두 보내므로 셋 다 필수다 (빠진 값을 몰래 기본값으로 바꾸지 않게).
 * joinPolicy(T4-6)는 빠지면 지금 값을 그대로 둔다 (T4-5 이전 모양의 요청이 참가 방식을 몰래 바꾸지 않게).
 */
public record LeagueSettingsRequest(

        @NotBlank(message = "리그 이름을 입력해 주세요.")
        @Size(max = 30, message = "리그 이름은 30자 이하여야 합니다.")
        String name,

        @NotNull(message = "랭킹 방식을 골라 주세요.")
        RankingMode rankingMode,

        @NotNull(message = "공개 여부를 골라 주세요.")
        LeagueVisibility visibility,

        JoinPolicy joinPolicy
) {

    /** 참가 방식은 지금 값 그대로 */
    public LeagueSettingsRequest(String name, RankingMode rankingMode, LeagueVisibility visibility) {
        this(name, rankingMode, visibility, null);
    }
}
