package io.github.limjunhee.lpranking.league.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 초대 코드로 리그 참가 요청 (명세 §8.2).
 * 앞뒤 공백과 소문자는 서비스에서 정리한 뒤 찾으므로, 여기서는 비어 있는지만 검사한다.
 * 길이나 형식이 틀린 코드는 400이 아니라 "없는 코드"(404 INVALID_INVITE_CODE)로 응답한다.
 */
public record LeagueJoinRequest(

        @NotBlank(message = "초대 코드를 입력해 주세요.")
        String inviteCode
) {
}
