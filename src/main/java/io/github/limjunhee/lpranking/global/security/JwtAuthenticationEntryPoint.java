package io.github.limjunhee.lpranking.global.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * 로그인이 필요한 주소에 인증 없이 들어왔을 때 401 + 공통 에러 형식으로 응답한다 (명세 §5.3).
 *
 * 왜 따로 만드나: 이 상황은 컨트롤러에 도달하기 전, 보안 필터 단계에서 생긴다.
 * 그래서 @RestControllerAdvice(GlobalExceptionHandler)가 처리할 수 없고,
 * 그냥 두면 Spring Security 기본 응답(빈 본문 401 또는 로그인 페이지)이 나간다.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    // Spring Boot 4 기본 JSON 라이브러리인 Jackson 3 (tools.jackson 패키지)
    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(ErrorResponse.of(errorCode)));
    }
}
