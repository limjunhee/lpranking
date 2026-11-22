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
 * Swagger 기본값 테스트 (T2-5). 환경 변수 SWAGGER_ENABLED가 없으면 로그인 없이 Swagger를 쓸 수 있다.
 * 끈 경우는 SwaggerDisabledTest가 확인한다.
 */
@SpringBootTest
class SwaggerEnabledTest {

    @Autowired
    private WebApplicationContext context;

    @Test
    @DisplayName("SWAGGER_ENABLED가 없으면 로그인 없이 API 문서(/v3/api-docs)와 Swagger 화면이 열린다")
    void enabledByDefault() throws Exception {
        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
