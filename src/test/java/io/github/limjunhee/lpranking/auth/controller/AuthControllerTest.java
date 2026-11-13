package io.github.limjunhee.lpranking.auth.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 회원가입 API 테스트 (명세 §4.4 컨트롤러 테스트).
 * HTTP 요청 → 검증 → 서비스 → 예외 처리 → JSON 응답까지 실제 흐름대로 확인한다.
 *
 * [T1-2 전까지만 쓰는 임시 우회]
 * 아직 SecurityConfig가 없어서 Spring Security 기본 설정이 모든 요청을 막는다 (인증 필요 401, CSRF 검사 403).
 * 그래서 요청마다 csrf()와 user()를 붙여 기본 보안을 통과시킨다.
 * T1-2에서 회원가입을 인증 없이 허용하면 이 두 개를 지우고, "로그인 안 한 사용자도 201" 테스트를 추가한다.
 * (우회를 남겨 두면 보안 설정이 잘못돼도 테스트가 통과해 버리기 때문)
 */
@SpringBootTest
@Transactional
class AuthControllerTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // 실제 보안 필터 체인을 포함해서 MockMvc를 만든다 (보안을 끄지 않음)
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
                .build();
    }

    /** 회원가입 요청 + T1-2 전까지의 임시 우회(csrf, user) */
    private MockHttpServletRequestBuilder signupRequest(String json) {
        return post("/api/auth/signup")
                .with(csrf())                 // TODO(T1-2): 제거
                .with(user("tester"))         // TODO(T1-2): 제거
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    @Test
    @DisplayName("회원가입에 성공하면 201과 회원 정보를 응답하고, 비밀번호는 응답에 포함하지 않는다")
    void signup_201() throws Exception {
        String json = """
                { "email": "user@example.com", "password": "password123", "nickname": "협곡의왕" }
                """;

        mockMvc.perform(signupRequest(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.nickname").value("협곡의왕"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("이미 가입된 이메일이면 409와 DUPLICATE_EMAIL 에러를 응답한다")
    void signup_409_duplicateEmail() throws Exception {
        String json = """
                { "email": "dup@example.com", "password": "password123", "nickname": "협곡의왕" }
                """;
        mockMvc.perform(signupRequest(json)).andExpect(status().isCreated());

        mockMvc.perform(signupRequest(json))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"))
                .andExpect(jsonPath("$.message").value("이미 사용 중인 이메일입니다."));
    }

    @Test
    @DisplayName("입력값이 형식에 맞지 않으면 400과 INVALID_INPUT, 틀린 필드 이름을 응답한다")
    void signup_400_invalidInput() throws Exception {
        String json = """
                { "email": "not-an-email", "password": "short", "nickname": "a" }
                """;

        mockMvc.perform(signupRequest(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message", containsString("email")))
                .andExpect(jsonPath("$.message", containsString("password")))
                .andExpect(jsonPath("$.message", containsString("nickname")));
    }

    @Test
    @DisplayName("64자 이내여도 UTF-8 72바이트를 넘는 비밀번호는 400으로 거부한다 (BCrypt 제한)")
    void signup_400_passwordOver72Bytes() throws Exception {
        // 한글 25자 = 75바이트 (8~64자 조건은 통과하지만 72바이트 초과)
        String password = "가".repeat(25);
        String json = """
                { "email": "bytes@example.com", "password": "%s", "nickname": "협곡의왕" }
                """.formatted(password);

        mockMvc.perform(signupRequest(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message", containsString("72바이트")));
    }
}
