package io.github.limjunhee.lpranking.global.security;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 요청마다 access_token 쿠키를 꺼내 검증하고, 유효하면 SecurityContext에 로그인 정보를 넣는다 (명세 §5.1).
 *
 * - 토큰이 없거나 틀려도 여기서 막지 않고 그냥 다음으로 넘긴다.
 *   "이 주소에 로그인이 필요한가"는 SecurityConfig가 판단하고, 필요하면 EntryPoint가 401을 응답한다.
 * - 일부러 @Component로 등록하지 않는다. 등록하면 Spring Boot가 일반 서블릿 필터로도 자동 등록해서
 *   보안 필터 체인 안과 밖에서 두 번 실행된다. SecurityConfig에서 직접 생성해 체인에만 넣는다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtProvider jwtProvider;
    private final CookieUtil cookieUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        cookieUtil.extractAccessToken(request)
                .flatMap(jwtProvider::parseUserId)
                .ifPresent(userId -> {
                    // principal = 사용자 id(Long). 컨트롤러에서 @AuthenticationPrincipal Long userId로 받는다.
                    // 권한(ROLE)은 쓰지 않으므로 빈 목록.
                    var authentication = UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of());
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                });

        filterChain.doFilter(request, response);
    }
}
