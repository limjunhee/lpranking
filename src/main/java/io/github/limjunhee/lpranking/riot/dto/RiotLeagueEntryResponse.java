package io.github.limjunhee.lpranking.riot.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 랭크 정보 한 항목 (/lol/league/v4/entries/by-puuid/{puuid} 응답 배열의 원소).
 * - 큐마다 한 항목이 온다 (솔로랭크 RANKED_SOLO_5x5, 자유랭크 RANKED_FLEX_SR 등).
 *   어떤 큐를 쓸지 고르는 일은 수집기(T2-2)가 한다.
 * - rank는 디비전(I~IV). 마스터 이상도 "I"로 오지만 의미가 없다 (명세 §6.6).
 * - 랭크 기록이 없으면 배열 자체가 비어서 온다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RiotLeagueEntryResponse(
        String queueType,
        String tier,
        String rank,
        int leaguePoints,
        int wins,
        int losses
) {
}
