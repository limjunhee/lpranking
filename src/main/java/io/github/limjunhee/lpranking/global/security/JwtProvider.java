package io.github.limjunhee.lpranking.global.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

/**
 * JWT 발급·검증 (명세 §5).
 * - 토큰 내용(claim)은 sub(사용자 id)와 만료 시간뿐이다. 이메일 같은 개인정보는 넣지 않는다.
 *   (JWT는 암호화가 아니라 서명이라서, 누구나 내용을 디코딩해서 읽을 수 있기 때문)
 * - 서명 키는 환경 변수 JWT_SECRET(Base64, 32바이트 이상)에서 만든다.
 */
@Component
public class JwtProvider {

    private final SecretKey key;
    private final Duration accessTokenExpiration;

    public JwtProvider(
            @Value("${lpranking.jwt.secret}") String secret,
            @Value("${lpranking.jwt.access-token-expiration-minutes}") long accessTokenExpirationMinutes) {
        // 32바이트(256비트) 미만이면 jjwt가 WeakKeyException을 던져 앱이 시작되지 않는다 → 약한 키를 조기에 발견
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.accessTokenExpiration = Duration.ofMinutes(accessTokenExpirationMinutes);
    }

    /** 로그인 성공 시 발급하는 액세스 토큰 */
    public String createAccessToken(Long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenExpiration)))
                .signWith(key)
                .compact();
    }

    /**
     * 토큰이 유효하면 사용자 id를, 아니면 빈 값을 돌려준다.
     * 서명 위조, 만료, 형식 오류를 모두 "인증 안 됨"으로 같게 처리한다 (어떤 이유로 실패했는지 외부에 알릴 필요가 없음).
     */
    public Optional<Long> parseUserId(String token) {
        try {
            String subject = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
            return Optional.of(Long.valueOf(subject));
        } catch (JwtException | IllegalArgumentException e) {
            // IllegalArgumentException: 빈 토큰, sub가 숫자가 아닌 경우(NumberFormatException) 등
            return Optional.empty();
        }
    }

    public Duration getAccessTokenExpiration() {
        return accessTokenExpiration;
    }
}
