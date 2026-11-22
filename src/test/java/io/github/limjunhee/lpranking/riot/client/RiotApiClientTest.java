package io.github.limjunhee.lpranking.riot.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.dto.RiotLeagueEntryResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;

/**
 * RiotApiClient 테스트 (명세 §7.4, 완료 조건: MockRestServiceServer로 404·429 처리 테스트).
 *
 * - 실제 Riot 서버를 부르지 않는다 (명세 §0 규칙 7). MockRestServiceServer가 가짜 응답을 돌려준다.
 * - Spring·DB 없이 객체를 직접 만들어 빠르게 돈다.
 * - 429 대기는 실제로 하지 않고, 기다리려 한 시간만 기록해서 검증한다.
 */
class RiotApiClientTest {

    private static final String API_KEY = "test-riot-api-key";
    private static final String ACCOUNT_URL = "https://asia.api.riotgames.com";
    private static final String PLATFORM_URL = "https://kr.api.riotgames.com";

    /** 공백이 든 Riot ID는 URL 인코딩되어 나간다 */
    private static final String ACCOUNT_REQUEST = ACCOUNT_URL + "/riot/account/v1/accounts/by-riot-id/Hide%20on%20bush/KR1";
    private static final String ENTRIES_REQUEST = PLATFORM_URL + "/lol/league/v4/entries/by-puuid/test-puuid";

    private static final String ACCOUNT_JSON = """
            { "puuid": "test-puuid", "gameName": "Hide on bush", "tagLine": "KR1" }
            """;

    private MockRestServiceServer server;
    private RiotApiClient client;

    /** 기다리려 한 시간 기록 (실제로는 기다리지 않음) */
    private final List<Duration> sleeps = new ArrayList<>();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RiotApiClient(builder, API_KEY, ACCOUNT_URL, PLATFORM_URL, sleeps::add);
    }

    // ===== 정상 응답 =====

    @Test
    @DisplayName("Riot ID로 계정을 조회한다 (asia 주소, X-Riot-Token 헤더)")
    void getAccount_success() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Riot-Token", API_KEY))
                .andRespond(withSuccess(ACCOUNT_JSON, MediaType.APPLICATION_JSON));

        RiotAccountResponse account = client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);

        assertThat(account.puuid()).isEqualTo("test-puuid");
        assertThat(account.gameName()).isEqualTo("Hide on bush");
        assertThat(account.tagLine()).isEqualTo("KR1");
        server.verify();
    }

    @Test
    @DisplayName("PUUID로 랭크 정보를 조회한다 (kr 주소). 모르는 필드가 있어도 무시한다")
    void getLeagueEntries_success() {
        String json = """
                [
                  { "leagueId": "x", "queueType": "RANKED_SOLO_5x5", "tier": "GOLD", "rank": "II",
                    "leaguePoints": 50, "wins": 30, "losses": 25, "hotStreak": false },
                  { "queueType": "RANKED_FLEX_SR", "tier": "SILVER", "rank": "I",
                    "leaguePoints": 10, "wins": 5, "losses": 7 }
                ]
                """;
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andExpect(header("X-Riot-Token", API_KEY))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<RiotLeagueEntryResponse> entries = client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND);

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0))
                .isEqualTo(new RiotLeagueEntryResponse("RANKED_SOLO_5x5", "GOLD", "II", 50, 30, 25));
        server.verify();
    }

    @Test
    @DisplayName("랭크 기록이 없으면 빈 배열이 오고, 빈 목록을 돌려준다")
    void getLeagueEntries_unranked() {
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND)).isEmpty();
    }

    // ===== PUUID로 계정 조회 (T3-10) =====

    @Test
    @DisplayName("PUUID로 현재 Riot ID를 조회한다 (asia 주소, X-Riot-Token 헤더)")
    void getAccountByPuuid_success() {
        server.expect(once(), requestTo(ACCOUNT_URL + "/riot/account/v1/accounts/by-puuid/test-puuid"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Riot-Token", API_KEY))
                .andRespond(withSuccess("""
                        { "puuid": "test-puuid", "gameName": "페이커", "tagLine": "KR1" }
                        """, MediaType.APPLICATION_JSON));

        RiotAccountResponse account = client.getAccountByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND);

        assertThat(account).isEqualTo(new RiotAccountResponse("test-puuid", "페이커", "KR1"));
        server.verify();
    }

    @Test
    @DisplayName("PUUID 조회: 404는 RIOT_ACCOUNT_NOT_FOUND, 다른 키의 PUUID로 생기는 400은 RIOT_API_ERROR")
    void getAccountByPuuid_errors() {
        String url = ACCOUNT_URL + "/riot/account/v1/accounts/by-puuid/test-puuid";
        server.expect(once(), requestTo(url)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(once(), requestTo(url)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> client.getAccountByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RIOT_ACCOUNT_NOT_FOUND);
        assertThatThrownBy(() -> client.getAccountByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RIOT_API_ERROR);
        server.verify();
    }

    // ===== 404 =====

    @Test
    @DisplayName("404면 RIOT_ACCOUNT_NOT_FOUND 예외가 발생하고 재시도하지 않는다")
    void notFound() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_ACCOUNT_NOT_FOUND);
        server.verify();
        assertThat(sleeps).isEmpty();
    }

    // ===== 429 =====

    @Test
    @DisplayName("429 뒤 성공하면 Retry-After(초)만큼 기다렸다가 다시 시도해서 결과를 돌려준다")
    void tooManyRequests_thenSuccess() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "2"));
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withSuccess(ACCOUNT_JSON, MediaType.APPLICATION_JSON));

        RiotAccountResponse account = client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);

        assertThat(account.puuid()).isEqualTo("test-puuid");
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
        server.verify();
    }

    @Test
    @DisplayName("백그라운드 작업은 429에 최대 3번 재시도하고, 그래도 안 되면 RIOT_RATE_LIMITED 예외가 발생한다")
    void tooManyRequests_background_givesUpAfter3Retries() {
        server.expect(times(4), requestTo(ENTRIES_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "5"));

        assertThatThrownBy(() -> client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_RATE_LIMITED);
        // 첫 호출 1번 + 재시도 3번 = 4번 호출, 기다림은 3번
        server.verify();
        assertThat(sleeps).hasSize(3).containsOnly(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("사용자 요청은 429에 1번만 재시도하고, 그래도 안 되면 바로 RIOT_RATE_LIMITED(503)로 끝낸다")
    void tooManyRequests_userRequest_givesUpAfter1Retry() {
        server.expect(times(2), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "1"));

        assertThatThrownBy(() -> client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_RATE_LIMITED);
        server.verify();
        assertThat(sleeps).hasSize(1);
    }

    @Test
    @DisplayName("429에 Retry-After 헤더가 없으면 기본 1초를 기다린다")
    void tooManyRequests_withoutRetryAfter() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withSuccess(ACCOUNT_JSON, MediaType.APPLICATION_JSON));

        client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);

        assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("Retry-After가 음수면 기본 1초를 기다린다")
    void tooManyRequests_negativeRetryAfter() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "-3"));
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withSuccess(ACCOUNT_JSON, MediaType.APPLICATION_JSON));

        client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);

        assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
    }

    // ===== 사용자 요청의 429 대기 상한 5초 (결정 D2) =====

    @Test
    @DisplayName("사용자 요청에서 Retry-After가 5초를 넘으면 기다리지 않고 바로 RIOT_RATE_LIMITED로 끝낸다")
    void tooManyRequests_userRequest_retryAfterOverLimit_failsImmediately() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "6"));

        assertThatThrownBy(() -> client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_RATE_LIMITED);
        // 호출 1번, 기다림 0번
        server.verify();
        assertThat(sleeps).isEmpty();
    }

    @Test
    @DisplayName("사용자 요청에서 Retry-After가 정확히 5초면 기다렸다가 재시도한다 (경계값)")
    void tooManyRequests_userRequest_retryAfterAtLimit_waits() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "5"));
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withSuccess(ACCOUNT_JSON, MediaType.APPLICATION_JSON));

        RiotAccountResponse account = client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST);

        assertThat(account.puuid()).isEqualTo("test-puuid");
        assertThat(sleeps).containsExactly(Duration.ofSeconds(5));
        server.verify();
    }

    @Test
    @DisplayName("백그라운드 작업은 Retry-After가 길어도(90초) 그대로 기다렸다가 재시도한다")
    void tooManyRequests_background_waitsLongRetryAfter() {
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "90"));
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND)).isEmpty();
        assertThat(sleeps).containsExactly(Duration.ofSeconds(90));
        server.verify();
    }

    // ===== 401 · 403 · 5xx =====

    @Test
    @DisplayName("401이면 RIOT_API_KEY_INVALID 예외가 발생한다 (키 만료 등)")
    void unauthorized() {
        server.expect(once(), requestTo(ACCOUNT_REQUEST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.getAccountByRiotId("Hide on bush", "KR1", RiotRetryPolicy.USER_REQUEST))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_API_KEY_INVALID);
    }

    @Test
    @DisplayName("403이면 RIOT_API_KEY_INVALID 예외가 발생한다")
    void forbidden() {
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_API_KEY_INVALID);
    }

    @Test
    @DisplayName("5xx면 재시도하지 않고 RIOT_API_ERROR 예외가 발생한다")
    void serverError() {
        server.expect(once(), requestTo(ENTRIES_REQUEST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.getLeagueEntriesByPuuid("test-puuid", RiotRetryPolicy.BACKGROUND))
                .isInstanceOf(RiotApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RIOT_API_ERROR);
        server.verify();
        assertThat(sleeps).isEmpty();
    }
}
