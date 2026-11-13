package io.github.limjunhee.lpranking.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.limjunhee.lpranking.auth.dto.LoginRequest;
import io.github.limjunhee.lpranking.auth.dto.LoginResult;
import io.github.limjunhee.lpranking.auth.dto.SignupRequest;
import io.github.limjunhee.lpranking.auth.dto.UserResponse;
import io.github.limjunhee.lpranking.auth.service.AuthService;
import io.github.limjunhee.lpranking.global.security.CookieUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 인증 API. 컨트롤러는 요청을 받아 검증(@Valid)하고 서비스를 호출하는 역할만 한다 (명세 §3).
 * 쿠키를 응답 헤더에 붙이는 일은 HTTP에 관한 것이라 컨트롤러가 맡는다.
 */
@Tag(name = "인증", description = "회원가입, 로그인, 로그아웃, 내 정보")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CookieUtil cookieUtil;

    @Operation(summary = "회원가입")
    @PostMapping("/signup")
    public ResponseEntity<UserResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }

    @Operation(summary = "로그인", description = "성공하면 access_token을 httpOnly 쿠키로 내려준다. 응답 본문에는 토큰이 없다.")
    @PostMapping("/login")
    public ResponseEntity<UserResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieUtil.createAccessTokenCookie(result.accessToken()).toString())
                .body(result.user());
    }

    @Operation(summary = "로그아웃", description = "access_token 쿠키를 지운다.")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        // 서버에 세션이 없으므로(STATELESS) 할 일은 브라우저의 쿠키를 지우는 것뿐이다.
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieUtil.deleteAccessTokenCookie().toString())
                .build();
    }

    @Operation(summary = "내 정보", description = "프론트는 토큰을 읽을 수 없으므로 이 API로 로그인 상태를 확인한다.")
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(authService.getMe(userId));
    }
}
