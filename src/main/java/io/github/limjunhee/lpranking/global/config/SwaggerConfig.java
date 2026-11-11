package io.github.limjunhee.lpranking.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/**
 * Swagger(OpenAPI) 문서 기본 정보.
 * 인증은 httpOnly 쿠키라 브라우저가 자동으로 보내므로, Swagger UI에 토큰 입력칸을 따로 두지 않는다.
 * (로그인 API를 Swagger에서 호출하면 같은 출처라 이후 요청에 쿠키가 붙는다)
 */
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("LPRanking API")
                        .description("롤 친구 랭킹 리그 — 친구들의 솔로랭크 주간 상승량 랭킹 서비스")
                        .version("v1"));
    }
}
