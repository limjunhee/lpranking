package io.github.limjunhee.lpranking.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 비밀번호 해시 방식 설정 (명세 §5.4).
 * SecurityConfig(T1-2)와 분리한 이유:
 * - 회원가입(T1-1)에서 바로 필요하지만 SecurityConfig는 T1-2 범위다.
 * - "비밀번호를 어떻게 해시하나"와 "어떤 요청을 허용하나"는 서로 다른 관심사다.
 * - SecurityConfig가 인증 관련 빈을 참조할 때 순환 참조가 생기는 걸 피한다.
 */
@Configuration
public class PasswordEncoderConfig {

    /**
     * BCrypt: 해시할 때마다 무작위 솔트를 섞고, 일부러 느리게 계산해서 무차별 대입 공격을 어렵게 만든다.
     * 같은 비밀번호도 매번 다른 해시가 나오므로 비교는 equals가 아니라 matches()로 한다.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
