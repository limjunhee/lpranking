package io.github.limjunhee.lpranking.auth.service;

import java.nio.charset.StandardCharsets;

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
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    /** BCrypt가 처리할 수 있는 최대 길이 (바이트) */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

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
     */
    public LoginResult login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .filter(found -> passwordMatches(request.password(), found.getPassword()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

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
