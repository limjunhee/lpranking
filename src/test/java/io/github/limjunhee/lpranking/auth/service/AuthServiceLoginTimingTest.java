package io.github.limjunhee.lpranking.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import io.github.limjunhee.lpranking.auth.dto.LoginRequest;
import io.github.limjunhee.lpranking.global.exception.BusinessException;
import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.security.JwtProvider;
import io.github.limjunhee.lpranking.user.entity.User;
import io.github.limjunhee.lpranking.user.repository.UserRepository;

/**
 * 로그인 응답 시간 맞추기 테스트 (T4-1, 명세 §8.1 결정 D4 개선).
 * 시간을 직접 재면 컴퓨터 상태에 따라 결과가 흔들리므로, "가입 안 된 이메일이어도 비밀번호 비교(BCrypt)가 똑같이 한 번 일어나는지"를 확인한다.
 * 실제 DB·BCrypt로 401이 나는지는 AuthServiceTest가 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceLoginTimingTest {

    private static final String DUMMY_HASH = "dummy-hash";

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtProvider jwtProvider;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        // 앱 시작(생성자) 때 가짜 해시를 한 번 만든다
        given(passwordEncoder.encode(anyString())).willReturn(DUMMY_HASH);
        authService = new AuthService(userRepository, passwordEncoder, jwtProvider);
    }

    @Test
    @DisplayName("가짜 해시는 서비스를 만들 때 한 번만 만든다 (로그인할 때마다 만들지 않음)")
    void dummyHash_createdOnce() {
        given(userRepository.findByEmail("nobody@example.com")).willReturn(Optional.empty());

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password123")))
                    .isInstanceOf(BusinessException.class);
        }

        verify(passwordEncoder, times(1)).encode(anyString());
    }

    @Test
    @DisplayName("가입 안 된 이메일: 가짜 해시와 비교를 한 번 하고 INVALID_CREDENTIALS")
    void unknownEmail_comparesWithDummyHash() {
        given(userRepository.findByEmail("nobody@example.com")).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password123")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        verify(passwordEncoder, times(1)).matches("password123", DUMMY_HASH);
        verify(jwtProvider, never()).createAccessToken(any());
    }

    @Test
    @DisplayName("가입 안 된 이메일인데 가짜 해시와 맞았다고 나와도 로그인은 실패한다")
    void unknownEmail_dummyMatchStillFails() {
        given(userRepository.findByEmail("nobody@example.com")).willReturn(Optional.empty());
        given(passwordEncoder.matches("password123", DUMMY_HASH)).willReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password123")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        verify(jwtProvider, never()).createAccessToken(any());
    }

    @Test
    @DisplayName("가입된 이메일 + 틀린 비밀번호: 그 사람의 해시와 비교를 한 번 하고 INVALID_CREDENTIALS (가짜 해시는 안 씀)")
    void knownEmail_wrongPassword_comparesWithUserHash() {
        User user = User.create("login@example.com", "user-hash", "협곡의왕");
        given(userRepository.findByEmail("login@example.com")).willReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("login@example.com", "wrong-password")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        verify(passwordEncoder, times(1)).matches("wrong-password", "user-hash");
        verify(passwordEncoder, never()).matches(anyString(), eq(DUMMY_HASH));
    }

    @Test
    @DisplayName("72바이트를 넘는 비밀번호: 이메일이 있든 없든 비교 없이 실패 (둘 다 빨라서 시간 차이 없음)")
    void tooLongPassword_noComparisonEitherWay() {
        String tooLong = "a".repeat(73);
        User user = User.create("login@example.com", "user-hash", "협곡의왕");
        given(userRepository.findByEmail("login@example.com")).willReturn(Optional.of(user));
        given(userRepository.findByEmail("nobody@example.com")).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("login@example.com", tooLong)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", tooLong)))
                .isInstanceOf(BusinessException.class);

        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("가입된 이메일 + 맞는 비밀번호: 토큰 발급 (기존 동작 그대로)")
    void knownEmail_correctPassword_issuesToken() {
        User user = User.create("login@example.com", "user-hash", "협곡의왕");
        given(userRepository.findByEmail("login@example.com")).willReturn(Optional.of(user));
        given(passwordEncoder.matches("password123", "user-hash")).willReturn(true);
        given(jwtProvider.createAccessToken(any())).willReturn("token");

        assertThat(authService.login(new LoginRequest("login@example.com", "password123")).accessToken())
                .isEqualTo("token");
    }
}
