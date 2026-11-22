package io.github.limjunhee.lpranking.global.config;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Swagger 끄기 테스트 (T2-5). 운영 서버를 외부에 공개하기 전(T3-8)에 SWAGGER_ENABLED=false로 API 문서를 숨긴다.
 * 테스트 설정 파일(src/test/resources/application.properties)에도 메인과 같은 springdoc 줄이 있어야 이 값이 반영된다
 * (테스트 설정 파일이 메인 설정 파일을 통째로 대신하기 때문).
 */
@SpringBootTest(properties = "SWAGGER_ENABLED=false")
class SwaggerDisabledTest {

    @Autowired
    private WebApplicationContext context;

    @Test
    @DisplayName("SWAGGER_ENABLED=false면 API 문서·Swagger 화면 설정·Swagger 화면이 모두 404로 닫힌다")
    void disabled() throws Exception {
        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }
}
