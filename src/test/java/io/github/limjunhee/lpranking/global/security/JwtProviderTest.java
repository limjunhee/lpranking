package io.github.limjunhee.lpranking.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.security.WeakKeyException;

/**
 * JwtProvider 단위 테스트. Spring이나 DB 없이 객체를 직접 만들어 빠르게 검증한다.
 * (아래 키들은 테스트 전용 가짜 값이다. 실제 서비스 키가 아니다.)
 */
class JwtProviderTest {

    private static final String SECRET = "dGVzdC1vbmx5LWR1bW15LWp3dC1zZWNyZXQtMzJieXRlcyE=";
    private static final String OTHER_SECRET = "b3RoZXItZHVtbXktand0LXNlY3JldC1mb3ItdGVzdC0zMmJ5dGVz";
    private static final String SHORT_SECRET = "c2hvcnQ="; // "short" (5바이트)

    private final JwtProvider jwtProvider = new JwtProvider(SECRET, 120);

    @Test
    @DisplayName("발급한 토큰에서 사용자 id를 다시 꺼낼 수 있다")
    void createAndParse() {
        String token = jwtProvider.createAccessToken(42L);

        assertThat(jwtProvider.parseUserId(token)).contains(42L);
    }

    @Test
    @DisplayName("만료된 토큰은 인증되지 않는다")
    void expiredToken() {
        // 만료 시간을 -1분으로 만들어 이미 만료된 토큰을 만든다
        JwtProvider expiredProvider = new JwtProvider(SECRET, -1);
        String token = expiredProvider.createAccessToken(42L);

        assertThat(jwtProvider.parseUserId(token)).isEmpty();
    }

    @Test
    @DisplayName("다른 키로 서명된(위조된) 토큰은 인증되지 않는다")
    void tokenSignedWithOtherKey() {
        String forged = new JwtProvider(OTHER_SECRET, 120).createAccessToken(42L);

        assertThat(jwtProvider.parseUserId(forged)).isEmpty();
    }

    @Test
    @DisplayName("JWT 형식이 아니거나 빈 값이면 인증되지 않는다")
    void malformedToken() {
        assertThat(jwtProvider.parseUserId("not-a-jwt")).isEmpty();
        assertThat(jwtProvider.parseUserId("")).isEmpty();
    }

    @Test
    @DisplayName("비밀키가 32바이트보다 짧으면 시작 단계에서 바로 실패한다")
    void weakSecret() {
        assertThatThrownBy(() -> new JwtProvider(SHORT_SECRET, 120))
                .isInstanceOf(WeakKeyException.class);
    }
}
