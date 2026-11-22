// 백엔드 설정과 맞춘 숫자 (application.properties의 lpranking.league.*). 바꾸면 여기도 같이 바꾼다.

/** 한 사람이 리그장인 리그 최대 수 (lpranking.league.max-owned-leagues) */
export const MAX_OWNED_LEAGUES = 5

/** 리그 하나에 등록할 수 있는 플레이어 최대 수 (lpranking.league.max-players) */
export const MAX_PLAYERS_PER_LEAGUE = 20

/** 리그 이름 최대 길이 (LeagueCreateRequest @Size(max = 30)) */
export const LEAGUE_NAME_MAX = 30
