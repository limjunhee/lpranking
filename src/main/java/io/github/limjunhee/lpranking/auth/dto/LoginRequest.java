package io.github.limjunhee.lpranking.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 로그인 요청 (명세 §8.1).
 * 길이 규칙(8~64자 등)은 검사하지 않는다. 형식이 틀린 비밀번호도 "이메일 또는 비밀번호가 틀림"으로
 * 같은 응답을 주기 위해서다 (가입 규칙을 로그인 응답으로 유추할 수 없게).
 */
public record LoginRequest(

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "올바른 이메일 형식이 아닙니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        String password
) {
}
