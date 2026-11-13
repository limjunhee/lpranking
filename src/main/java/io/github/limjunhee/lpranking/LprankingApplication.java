
package io.github.limjunhee.lpranking;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// 로그인은 JWT 쿠키로 직접 처리하므로 Spring Boot가 만드는 기본 사용자(user / 임시 비밀번호)는 쓰지 않는다.
// 제외하지 않으면 시작할 때마다 콘솔에 "Using generated security password"가 찍힌다. (명세서 §5.3, 결정 D5)
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class LprankingApplication {

	public static void main(String[] args) {
		// 서버(EC2, Docker)의 OS 타임존과 관계없이 LocalDateTime.now()가 한국 시간이 되도록 고정
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(LprankingApplication.class, args);
	}

}
