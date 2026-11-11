package io.github.limjunhee.lpranking.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA Auditing 활성화 — @CreatedDate 필드를 저장 시점에 자동으로 채운다.
 * 메인 클래스가 아니라 별도 설정 클래스에 두는 이유: @WebMvcTest 같은 슬라이스 테스트는
 * JPA 설정을 로드하지 않는데, 메인 클래스에 붙어 있으면 그 테스트들이 Auditing 때문에 실패한다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
