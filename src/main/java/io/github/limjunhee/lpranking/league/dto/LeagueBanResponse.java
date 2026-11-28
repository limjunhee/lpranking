package io.github.limjunhee.lpranking.league.dto;

import java.time.LocalDateTime;

/** 차단 목록의 한 줄 (T4-11, 리그장에게만). 닉네임만(이메일 없음) */
public record LeagueBanResponse(
        Long userId,
        String nickname,
        LocalDateTime bannedAt
) {
}
