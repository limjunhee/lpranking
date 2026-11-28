package io.github.limjunhee.lpranking.league.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 리그장 넘기기 요청 (T4-9). 받을 사람의 회원 id. 그 사람은 이 리그의 멤버여야 한다.
 */
public record OwnerTransferRequest(

        @NotNull(message = "리그장을 받을 멤버를 골라 주세요.")
        Long userId
) {
}
