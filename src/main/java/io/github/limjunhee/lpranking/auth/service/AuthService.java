package io.github.limjunhee.lpranking.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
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

@Service
@Transactional(readOnly = true)
public class AuthService {

    /** BCrypt가 처리할 수 있는 최대 길이 (바이트) */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    /**
     * 가입 안 된 이메일로 로그인할 때 비교에 쓰는 가짜 해시 (T4-1, 명세 §8.1 결정 D4 개선).
     * 실제 비밀번호와 같은 PasswordEncoder로 앱 시작 때 한 번 만들어서, 비교에 걸리는 시간이 같다.
     * 원문은 매번 무작위라 아무도 모르고, 맞더라도 로그인은 실패 처리한다.
     */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * 회원가입: 이메일 중복 확인 → 비밀번호 BCrypt 해시 → 저장.
     */
    @Transactional
    public UserResponse signup(SignupRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        User user = User.create(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.nickname());

        try {
            // saveAndFlush: INSERT를 바로 실행해서, UNIQUE 제약 위반을 이 자리에서 잡을 수 있게 한다.
            return UserResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일로 거의 동시에 두 요청이 들어오면 둘 다 위의 중복 확인을 통과할 수 있다.
            // 최종 방어선은 DB의 UNIQUE 제약이고, 그 위반도 같은 409로 응답한다.
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
    }

    /**
     * 로그인: 이메일로 회원 조회 → 비밀번호 비교 → JWT 발급.
     * 이메일이 없는 경우와 비밀번호가 틀린 경우를 같은 INVALID_CREDENTIALS로 응답한다 (명세 §8.1).
     * 구분해서 알려 주면 "이 이메일은 가입돼 있다"는 정보가 새어 나가기 때문이다.
     *
     * 응답 시간도 맞춘다 (T4-1): 이메일이 없을 때 바로 실패하면 BCrypt 비교를 건너뛰어 응답이 눈에 띄게 빨라지고,
     * 시간만 재도 가입 여부를 알 수 있다(타이밍 공격). 그래서 이메일이 없어도 가짜 해시와 한 번 비교한다.
     */
    public LoginResult login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(request.email());
        String hashToCompare = found.map(User::getPassword).orElse(dummyPasswordHash);
        boolean matches = passwordMatches(request.password(), hashToCompare);

        if (found.isEmpty() || !matches) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        User user = found.get();

        String accessToken = jwtProvider.createAccessToken(user.getId());
        return new LoginResult(UserResponse.from(user), accessToken);
    }

    /**
     * 내 정보: 토큰 속 사용자 id로 조회.
     * 토큰은 유효한데 회원이 사라진 경우(탈퇴 등)는 로그인 안 된 것과 같이 401로 응답한다.
     */
    public UserResponse getMe(Long userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    /**
     * BCrypt는 72바이트까지만 비교한다. 가입 때 72바이트 초과 비밀번호를 막았으므로(SignupRequest),
     * 로그인 때 72바이트를 넘는 입력은 맞을 수가 없다 → 비교 없이 실패 처리해서 예외나 오판을 막는다.
     */
    private boolean passwordMatches(String rawPassword, String encodedPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }
}
