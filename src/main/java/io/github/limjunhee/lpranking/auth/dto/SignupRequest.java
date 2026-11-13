package io.github.limjunhee.lpranking.auth.dto;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청 (명세 §8.1).
 * 검증: 이메일 형식, 비밀번호 8~64자, 닉네임 2~20자.
 */
public record SignupRequest(

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "올바른 이메일 형식이 아닙니다.")
        @Size(max = 100, message = "이메일은 100자 이하여야 합니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8~64자여야 합니다.")
        String password,

        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 20, message = "닉네임은 2~20자여야 합니다.")
        String nickname
) {

    /** BCrypt가 처리할 수 있는 최대 길이 (바이트) */
    private static final int BCRYPT_MAX_BYTES = 72;

    /**
     * BCrypt는 비밀번호를 72바이트까지만 처리한다.
     * 64자 제한 안이어도 한글(UTF-8에서 1자 = 3바이트)이 많으면 72바이트를 넘을 수 있어서 따로 검사한다.
     * 넘는 비밀번호를 그대로 해시하면 Spring Security가 예외를 던져 500 에러가 나므로, 미리 400으로 거부한다.
     * (@JsonIgnore: JSON 필드나 Swagger 스키마에 이 검사 메서드가 나타나지 않게)
     */
    @JsonIgnore
    @AssertTrue(message = "비밀번호는 UTF-8 기준 72바이트 이하여야 합니다. (한글은 1자에 3바이트)")
    public boolean isPasswordWithin72Bytes() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }
}
