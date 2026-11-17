package io.github.limjunhee.lpranking.league.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 리그에 Riot ID 등록 요청 (명세 §8.3). 예: { "gameName": "Hide on bush", "tagLine": "KR1" }
 * Riot 공식 규칙(게임 이름 3~16자, 태그 3~5자)보다 넉넉하게 게임 이름 20자, 태그 10자까지만 막는다.
 * 규칙에 맞지 않는 이름은 Riot이 "없는 계정"(404 RIOT_ACCOUNT_NOT_FOUND)으로 알려 준다.
 */
public record LeaguePlayerRegisterRequest(

        @NotBlank(message = "게임 이름을 입력해 주세요.")
        @Size(max = 20, message = "게임 이름은 20자 이하여야 합니다.")
        String gameName,

        @NotBlank(message = "태그를 입력해 주세요.")
        @Size(max = 10, message = "태그는 10자 이하여야 합니다.")
        String tagLine
) {
}
