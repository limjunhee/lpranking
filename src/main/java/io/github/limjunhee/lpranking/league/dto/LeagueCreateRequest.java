package io.github.limjunhee.lpranking.league.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 리그 생성 요청 (명세 §8.2). 이름 1~30자.
 * @NotBlank가 빈 값과 공백만 있는 값을 막으므로, 최소 1자 조건은 따로 쓰지 않는다.
 */
public record LeagueCreateRequest(

        @NotBlank(message = "리그 이름을 입력해 주세요.")
        @Size(max = 30, message = "리그 이름은 30자 이하여야 합니다.")
        String name
) {
}
