package io.github.limjunhee.lpranking.riot.client;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import io.github.limjunhee.lpranking.global.exception.ErrorCode;
import io.github.limjunhee.lpranking.global.util.Sleeper;
import io.github.limjunhee.lpranking.riot.dto.RiotAccountResponse;
import io.github.limjunhee.lpranking.riot.dto.RiotLeagueEntryResponse;
import io.github.limjunhee.lpranking.riot.exception.RiotApiException;
import lombok.extern.slf4j.Slf4j;

/**
 * Riot API 호출 (명세 §7.4).
 * - 계정 API는 지역 단위 주소(asia), 랭크 API는 서버 단위 주소(kr)를 쓴다.
 * - API 키는 X-Riot-Token 헤더로 보낸다 (환경 변수 RIOT_API_KEY). 키는 절대 로그에 남기지 않는다.
 *
 * 응답 코드 처리
 * | 응답            | 처리                                                         |
 * | 404             | RIOT_ACCOUNT_NOT_FOUND                                       |
 * | 429             | Retry-After(초)만큼 기다렸다가 재시도, 정책별 횟수 초과 시 RIOT_RATE_LIMITED |
 * |                 | (USER_REQUEST는 Retry-After가 5초를 넘으면 기다리지 않고 바로 RIOT_RATE_LIMITED) |
 * | 401, 403        | RIOT_API_KEY_INVALID (에러 로그. 개발 키 24시간 만료 가능성이 큼) |
 * | 5xx, 연결 실패 등 | RIOT_API_ERROR                                               |
 */
@Slf4j
@Component
public class RiotApiClient {

    static final String RIOT_TOKEN_HEADER = "X-Riot-Token";

    /** Retry-After 헤더가 없거나 읽을 수 없을 때 기다릴 시간 */
    static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(1);

    private final RestClient accountClient;
    private final RestClient platformClient;
    private final Sleeper sleeper;

    /** 실제 실행용: Spring Boot가 제공하는 RestClient.Builder가 있으면 쓰고, 없으면 기본 빌더를 쓴다. */
    @Autowired
    public RiotApiClient(
            ObjectProvider<RestClient.Builder> restClientBuilder,
            @Value("${lpranking.riot.api-key}") String apiKey,
            @Value("${lpranking.riot.account-base-url}") String accountBaseUrl,
            @Value("${lpranking.riot.platform-base-url}") String platformBaseUrl) {
        this(restClientBuilder.getIfAvailable(RestClient::builder), apiKey, accountBaseUrl, platformBaseUrl,
                Sleeper.threadSleep());
    }

    /** 테스트용: MockRestServiceServer가 연결된 빌더와, 실제로 기다리지 않는 Sleeper를 넣을 수 있다. */
    RiotApiClient(RestClient.Builder builder, String apiKey, String accountBaseUrl, String platformBaseUrl,
            Sleeper sleeper) {
        // clone(): 두 클라이언트가 같은 빌더 설정을 공유하되, 주소만 다르게 만든다
        this.accountClient = builder.clone()
                .baseUrl(accountBaseUrl)
                .defaultHeader(RIOT_TOKEN_HEADER, apiKey)
                .build();
        this.platformClient = builder.clone()
                .baseUrl(platformBaseUrl)
                .defaultHeader(RIOT_TOKEN_HEADER, apiKey)
                .build();
        this.sleeper = sleeper;
    }

    /** Riot ID(게임 이름#태그)로 계정(PUUID) 조회 */
    public RiotAccountResponse getAccountByRiotId(String gameName, String tagLine, RiotRetryPolicy retryPolicy) {
        return callWithRetry(retryPolicy, () -> accountClient.get()
                .uri("/riot/account/v1/accounts/by-riot-id/{gameName}/{tagLine}", gameName, tagLine)
                .retrieve()
                .body(RiotAccountResponse.class));
    }

    /**
     * PUUID로 계정(현재 Riot ID) 조회 (T3-10 닉네임 동기화).
     * PUUID는 바뀌지 않으므로, 닉네임을 바꾼 사람의 현재 gameName#tagLine을 알아낼 수 있다.
     * PUUID는 API 키마다 달라서, 다른 키로 얻은 PUUID를 넣으면 Riot이 오류(보통 400)를 돌려준다 → RIOT_API_ERROR.
     */
    public RiotAccountResponse getAccountByPuuid(String puuid, RiotRetryPolicy retryPolicy) {
        return callWithRetry(retryPolicy, () -> accountClient.get()
                .uri("/riot/account/v1/accounts/by-puuid/{puuid}", puuid)
                .retrieve()
                .body(RiotAccountResponse.class));
    }

    /** PUUID로 랭크 정보 조회. 랭크 기록이 없으면 빈 목록 */
    public List<RiotLeagueEntryResponse> getLeagueEntriesByPuuid(String puuid, RiotRetryPolicy retryPolicy) {
        List<RiotLeagueEntryResponse> entries = callWithRetry(retryPolicy, () -> platformClient.get()
                .uri("/lol/league/v4/entries/by-puuid/{puuid}", puuid)
                .retrieve()
                .body(new ParameterizedTypeReference<List<RiotLeagueEntryResponse>>() {
                }));
        return entries == null ? List.of() : entries;
    }

    /**
     * 호출하고, 429면 Retry-After만큼 기다렸다가 다시 시도한다. 나머지 실패는 ErrorCode로 바꿔 던진다.
     * catch 순서가 중요하다: 구체적인 예외(429·404·401·403) → 넓은 예외(5xx → 그 밖의 모든 RestClient 오류).
     */
    private <T> T callWithRetry(RiotRetryPolicy retryPolicy, Supplier<T> call) {
        int retries = 0;
        while (true) {
            try {
                return call.get();
            } catch (HttpClientErrorException.TooManyRequests e) {
                if (retries >= retryPolicy.maxRetries()) {
                    log.warn("Riot API 호출 한도 초과: 재시도 {}회 후 포기", retries);
                    throw new RiotApiException(ErrorCode.RIOT_RATE_LIMITED);
                }
                Duration waitTime = retryAfter(e.getResponseHeaders());
                if (!retryPolicy.canWait(waitTime)) {
                    // 사용자 요청인데 오래 기다려야 하면, 기다리지 않고 바로 "잠시 후 다시 시도"로 끝낸다 (결정 D2)
                    log.warn("Riot API 429: Retry-After {}초가 {} 정책의 대기 상한을 넘어 재시도하지 않음",
                            waitTime.toSeconds(), retryPolicy);
                    throw new RiotApiException(ErrorCode.RIOT_RATE_LIMITED);
                }
                log.info("Riot API 429 → {}초 후 재시도 ({}/{})", waitTime.toSeconds(), retries + 1, retryPolicy.maxRetries());
                sleep(waitTime);
                retries++;
            } catch (HttpClientErrorException.NotFound e) {
                throw new RiotApiException(ErrorCode.RIOT_ACCOUNT_NOT_FOUND);
            } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
                log.error("Riot API 키가 거부됨 ({}). 개발 키라면 24시간 만료를 확인하고 RIOT_API_KEY를 교체할 것", e.getStatusCode());
                throw new RiotApiException(ErrorCode.RIOT_API_KEY_INVALID);
            } catch (HttpServerErrorException e) {
                log.warn("Riot 서버 오류: {}", e.getStatusCode());
                throw new RiotApiException(ErrorCode.RIOT_API_ERROR);
            } catch (RestClientException e) {
                // 연결 실패·타임아웃(ResourceAccessException), 예상 못 한 4xx, 응답 JSON 해석 실패 등
                log.warn("Riot API 호출 실패: {}", e.getMessage());
                throw new RiotApiException(ErrorCode.RIOT_API_ERROR);
            }
        }
    }

    /** Retry-After 헤더(초 단위)를 읽는다. 없거나, 숫자가 아니거나, 음수면 기본 1초 (명세 §7.4) */
    private Duration retryAfter(HttpHeaders headers) {
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) {
            return DEFAULT_RETRY_AFTER;
        }
        try {
            long seconds = Long.parseLong(value.trim());
            return seconds < 0 ? DEFAULT_RETRY_AFTER : Duration.ofSeconds(seconds);
        } catch (NumberFormatException e) {
            return DEFAULT_RETRY_AFTER;
        }
    }

    private void sleep(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            // 애플리케이션 종료 등으로 대기가 중단되면, 중단 신호를 되살리고 호출을 실패로 끝낸다
            Thread.currentThread().interrupt();
            throw new RiotApiException(ErrorCode.RIOT_API_ERROR);
        }
    }
}
