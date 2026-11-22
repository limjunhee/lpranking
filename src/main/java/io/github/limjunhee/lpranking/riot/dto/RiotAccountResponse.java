package io.github.limjunhee.lpranking.riot.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Riot 계정 조회 응답 (/riot/account/v1/accounts/by-riot-id/{gameName}/{tagLine}, /by-puuid/{puuid}).
 * puuid는 API 키마다 다른 값이라는 점에 주의 (기획서 §4-2).
 * ignoreUnknown: Riot이 응답에 필드를 추가해도 깨지지 않게, 필요한 필드만 받는다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RiotAccountResponse(String puuid, String gameName, String tagLine) {
}
