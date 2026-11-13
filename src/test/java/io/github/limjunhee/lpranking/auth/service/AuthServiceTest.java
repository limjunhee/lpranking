package io.github.limjunhee.lpranking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import io.github.limjunhee.lpranking.auth.dto.LoginRequest;
import io.github.limjunhee.lpranking.auth.dto.LoginResult;
import io.github.limjunhee.lpranking.auth.dto.SignupRequest;
import io.github.limjunhee.lpranking.auth.dto.UserResponse;
import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 인증 서비스 테스트 (명세 §4.4 서비스 테스트).
 * AuthService를 직접 호출하므로 HTTP·보안 필터와 무관하게 비즈니스 로직만 검증한다.
 * 테스트 DB(lpranking_test)를 실제로 사용하고, @Transactional로 테스트가 끝날 때마다 데이터를 롤백한다.
 */
@SpringBootTest
@Transactional
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtProvider jwtProvider;

    // ===== 회원가입 (T1-1) =====

    @Test
    @DisplayName("회원가입하면 회원이 저장되고, 비밀번호는 평문이 아닌 BCrypt 해시로 저장된다")
    void signup_success() {
        SignupRequest request = new SignupRequest("user@example.com", "password123", "협곡의왕");

        UserResponse response = authService.signup(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.email()).isEqualTo("user@example.com");
        assertThat(response.nickname()).isEqualTo("협곡의왕");

        User saved = userRepository.findById(response.id()).orElseThrow();
        assertThat(saved.getPassword())
                .isNotEqualTo("password123")
                .startsWith("$2")
                .hasSize(60);
        assertThat(passwordEncoder.matches("password123", saved.getPassword())).isTrue();
        // JPA Auditing(T0-1)이 생성 시각을 채웠는지도 함께 확인
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("이미 가입된 이메일로 가입하면 DUPLICATE_EMAIL 예외가 발생한다")
    void signup_duplicateEmail() {
        authService.signup(new SignupRequest("dup@example.com", "password123", "첫번째"));

        assertThatThrownBy(() -> authService.signup(new SignupRequest("dup@example.com", "password456", "두번째")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DUPLICATE_EMAIL);
    }

    // ===== 로그인 · 내 정보 (T1-2) =====

    @Test
    @DisplayName("로그인에 성공하면 회원 정보와, 그 회원 id가 담긴 토큰을 돌려준다")
    void login_success() {
        UserResponse signedUp = authService.signup(new SignupRequest("login@example.com", "password123", "협곡의왕"));

        LoginResult result = authService.login(new LoginRequest("login@example.com", "password123"));

        assertThat(result.user()).isEqualTo(signedUp);
        assertThat(jwtProvider.parseUserId(result.accessToken())).contains(signedUp.id());
    }

    @Test
    @DisplayName("비밀번호가 틀리면 INVALID_CREDENTIALS 예외가 발생한다")
    void login_wrongPassword() {
        authService.signup(new SignupRequest("login@example.com", "password123", "협곡의왕"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("login@example.com", "wrong-password")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("가입되지 않은 이메일도 비밀번호가 틀린 경우와 같은 INVALID_CREDENTIALS 예외가 발생한다")
    void login_unknownEmail() {
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password123")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("토큰 속 회원이 존재하지 않으면 내 정보 조회는 UNAUTHORIZED 예외가 발생한다")
    void getMe_userNotFound() {
        assertThatThrownBy(() -> authService.getMe(999_999L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }
}
