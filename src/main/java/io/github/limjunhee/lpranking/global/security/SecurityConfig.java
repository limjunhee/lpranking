package io.github.limjunhee.lpranking.global.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import lombok.RequiredArgsConstructor;

/**
 * 어떤 요청을 허용하고 막을지 정한다 (명세 §5.3).
 * 비밀번호 해시 방식(PasswordEncoder)은 PasswordEncoderConfig에 따로 있다 (명세 §5.4).
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtProvider jwtProvider;
    private final CookieUtil cookieUtil;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF 토큰 기능은 끈다. 대신 SameSite=Lax 쿠키 + 같은 출처(Vite 프록시/Nginx) 구조로 대응한다.
                // (다른 사이트에서 보낸 POST 요청에는 쿠키가 붙지 않으므로 인증된 요청이 될 수 없다)
                .csrf(AbstractHttpConfigurer::disable)
                // 폼 로그인·HTTP Basic·기본 로그아웃 대신 JSON API(/api/auth/*)를 쓴다
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // 서버에 세션을 만들지 않는다. 로그인 상태는 매 요청의 JWT 쿠키로만 판단한다.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception.authenticationEntryPoint(authenticationEntryPoint))
                .authorizeHttpRequests(auth -> auth
                        // 회원가입·로그인은 로그인 전에 쓰는 API
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login").permitAll()
                        // Swagger 문서 화면과 그 데이터
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // 에러 응답을 만드는 내부 경로 (막으면 404·500도 401로 바뀌어 보임)
                        .requestMatchers("/error").permitAll()
                        // 나머지 API와 그 밖의 모든 주소는 로그인 필요
                        .anyRequest().authenticated())
                // 아이디·비밀번호 로그인 필터보다 앞에서 JWT 쿠키를 확인한다
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider, cookieUtil),
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
