package io.github.limjunhee.lpranking.auth.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import jakarta.servlet.http.Cookie;

/**
 * 인증 API 테스트 (명세 §5, §8.1).
 * 실제 보안 필터 체인(SecurityConfig + JwtAuthenticationFilter)을 그대로 거친다.
 *
 * T1-1에서 쓰던 임시 우회(csrf(), user())는 T1-2에서 제거했다.
 * 이제 요청은 실제 사용자처럼 "로그인 안 한 상태" 또는 "access_token 쿠키를 가진 상태"로만 보낸다.
 */
@SpringBootTest
@Transactional
class AuthControllerTest {

    private static final String ACCESS_TOKEN = "access_token";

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

    // ===== 요청 헬퍼 (인증 정보 없이 보냄) =====

    private ResultActions signup(String email, String password, String nickname) throws Exception {
        String json = """
                { "email": "%s", "password": "%s", "nickname": "%s" }
                """.formatted(email, password, nickname);
        return mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions login(String email, String password) throws Exception {
        String json = """
                { "email": "%s", "password": "%s" }
                """.formatted(email, password);
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** 가입 → 로그인 후 응답으로 받은 access_token 쿠키 */
    private Cookie signupAndLogin(String email) throws Exception {
        signup(email, "password123", "협곡의왕").andExpect(status().isCreated());
        return login(email, "password123").andReturn().getResponse().getCookie(ACCESS_TOKEN);
    }

    // ===== 회원가입 =====

    @Test
    @DisplayName("로그인하지 않은 사용자도 회원가입할 수 있고, 201과 회원 정보를 응답한다 (비밀번호는 응답에 없음)")
    void signup_201_withoutLogin() throws Exception {
        signup("user@example.com", "password123", "협곡의왕")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.nickname").value("협곡의왕"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("이미 가입된 이메일이면 409와 DUPLICATE_EMAIL 에러를 응답한다")
    void signup_409_duplicateEmail() throws Exception {
        signup("dup@example.com", "password123", "협곡의왕").andExpect(status().isCreated());

        signup("dup@example.com", "password123", "협곡의왕")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"))
                .andExpect(jsonPath("$.message").value("이미 사용 중인 이메일입니다."));
    }

    @Test
    @DisplayName("입력값이 형식에 맞지 않으면 400과 INVALID_INPUT, 틀린 필드 이름을 응답한다")
    void signup_400_invalidInput() throws Exception {
        signup("not-an-email", "short", "a")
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
        signup("bytes@example.com", "가".repeat(25), "협곡의왕")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message", containsString("72바이트")));
    }

    // ===== 로그인 =====

    @Test
    @DisplayName("로그인에 성공하면 200과 회원 정보를 응답하고, 토큰은 본문이 아닌 httpOnly 쿠키로만 내려준다")
    void login_200_setsCookie() throws Exception {
        signup("login@example.com", "password123", "협곡의왕").andExpect(status().isCreated());

        login("login@example.com", "password123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("login@example.com"))
                .andExpect(jsonPath("$.nickname").value("협곡의왕"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(cookie().exists(ACCESS_TOKEN))
                .andExpect(cookie().httpOnly(ACCESS_TOKEN, true))
                .andExpect(cookie().path(ACCESS_TOKEN, "/"))
                .andExpect(cookie().maxAge(ACCESS_TOKEN, 7200))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401과 INVALID_CREDENTIALS를 응답하고 쿠키를 주지 않는다")
    void login_401_wrongPassword() throws Exception {
        signup("login@example.com", "password123", "협곡의왕").andExpect(status().isCreated());

        login("login@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(cookie().doesNotExist(ACCESS_TOKEN));
    }

    @Test
    @DisplayName("가입되지 않은 이메일도 비밀번호가 틀린 경우와 똑같은 응답을 준다")
    void login_401_unknownEmail() throws Exception {
        login("nobody@example.com", "password123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 올바르지 않습니다."));
    }

    // ===== 내 정보 =====

    @Test
    @DisplayName("access_token 쿠키가 있으면 내 정보를 응답한다")
    void me_200_withCookie() throws Exception {
        Cookie accessToken = signupAndLogin("me@example.com");

        mockMvc.perform(get("/api/auth/me").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("me@example.com"))
                .andExpect(jsonPath("$.nickname").value("협곡의왕"));
    }

    @Test
    @DisplayName("쿠키 없이 내 정보를 요청하면 401과 UNAUTHORIZED 에러 형식으로 응답한다")
    void me_401_withoutCookie() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));
    }

    @Test
    @DisplayName("위조된 토큰이 든 쿠키로 요청하면 401로 응답한다")
    void me_401_invalidToken() throws Exception {
        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(ACCESS_TOKEN, "forged.token.value")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    // ===== 로그아웃 =====

    @Test
    @DisplayName("로그아웃하면 204와 함께 access_token 쿠키를 Max-Age=0으로 덮어써서 지운다")
    void logout_204_deletesCookie() throws Exception {
        Cookie accessToken = signupAndLogin("logout@example.com");

        mockMvc.perform(post("/api/auth/logout").cookie(accessToken))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(ACCESS_TOKEN, 0))
                .andExpect(cookie().value(ACCESS_TOKEN, ""));
    }

    // ===== 보안 설정 =====

    @Test
    @DisplayName("Swagger 문서 데이터는 로그인 없이 열린다")
    void swagger_permitAll() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }
}
