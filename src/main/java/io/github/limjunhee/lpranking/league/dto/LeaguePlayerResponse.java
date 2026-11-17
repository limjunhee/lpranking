package io.github.limjunhee.lpranking.league.dto;

/**
 * 리그에 등록된 플레이어 한 명 (명세 §8.2 리그 상세의 players, §8.3 등록 응답).
 * riotId는 "gameName#tagLine" 형식이다. 예: "Hide on bush#KR1"
 * 리그 상세의 players는 Riot ID 이름순(게임 이름 → 태그)이다.
 */
public record LeaguePlayerResponse(Long playerId, String riotId) {
}
