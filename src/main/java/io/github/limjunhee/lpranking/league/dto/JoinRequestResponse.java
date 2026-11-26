package io.github.limjunhee.lpranking.league.dto;

import java.time.LocalDateTime;

/**
 * 대기 중인 참가 신청 하나 (T4-6, 리그장만 본다). 닉네임만 내보내고 이메일은 내보내지 않는다.
 */
public record JoinRequestResponse(
        Long requestId,
        Long userId,
        String nickname,
        LocalDateTime requestedAt
) {
}
