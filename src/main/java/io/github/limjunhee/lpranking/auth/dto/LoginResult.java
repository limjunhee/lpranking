package io.github.limjunhee.lpranking.auth.dto;

/**
 * 로그인 결과 (서비스 → 컨트롤러 전달용, API 응답 본문 아님).
 * 컨트롤러는 accessToken으로 쿠키를 만들고, 응답 본문에는 user만 담는다.
 * 토큰을 본문에 넣지 않는 이유: JS가 읽을 수 있는 곳에 토큰을 두지 않기 위해 (명세 §5.1).
 */
public record LoginResult(UserResponse user, String accessToken) {
}
