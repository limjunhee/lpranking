package io.github.limjunhee.lpranking.global.security;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * access_token 쿠키 만들기·지우기·읽기 (명세 §5.2).
 */
@Component
public class CookieUtil {

    public static final String ACCESS_TOKEN_COOKIE = "access_token";

    private final boolean secure;
    private final Duration maxAge;

    public CookieUtil(
            @Value("${lpranking.cookie.secure}") boolean secure,
            @Value("${lpranking.jwt.access-token-expiration-minutes}") long accessTokenExpirationMinutes) {
        this.secure = secure;
        // 쿠키 수명 = 토큰 수명 (120분 = 7200초). 토큰이 만료되면 브라우저도 쿠키를 지운다.
        this.maxAge = Duration.ofMinutes(accessTokenExpirationMinutes);
    }

    /**
     * 로그인 성공 시 내려줄 쿠키.
     * - HttpOnly: JS에서 읽을 수 없게 (XSS로 토큰을 훔쳐 가지 못하게)
     * - Secure: HTTPS에서만 전송 (로컬 false, 운영 true)
     * - SameSite=Lax: 다른 사이트에서 보낸 POST 요청에는 쿠키가 붙지 않음 (CSRF 대비)
     */
    public ResponseCookie createAccessTokenCookie(String token) {
        return baseCookie(token).maxAge(maxAge).build();
    }

    /** 로그아웃: 같은 이름·경로의 쿠키를 Max-Age=0으로 덮어써서 브라우저가 지우게 한다. */
    public ResponseCookie deleteAccessTokenCookie() {
        return baseCookie("").maxAge(Duration.ZERO).build();
    }

    /** 요청에 담긴 access_token 쿠키 값 (없거나 비어 있으면 빈 값) */
    public Optional<String> extractAccessToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> ACCESS_TOKEN_COOKIE.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }

    private ResponseCookie.ResponseCookieBuilder baseCookie(String value) {
        return ResponseCookie.from(ACCESS_TOKEN_COOKIE, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/");
    }
}
