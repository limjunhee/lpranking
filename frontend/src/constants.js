// 백엔드 설정과 맞춘 숫자 (application.properties의 lpranking.league.*). 바꾸면 여기도 같이 바꾼다.

/** 한 사람이 리그장인 리그 최대 수 (lpranking.league.max-owned-leagues) */
export const MAX_OWNED_LEAGUES = 5

/** 리그 하나에 등록할 수 있는 플레이어 최대 수 (lpranking.league.max-players) */
export const MAX_PLAYERS_PER_LEAGUE = 20

/** 리그 이름 최대 길이 (LeagueCreateRequest @Size(max = 30)) */
export const LEAGUE_NAME_MAX = 30

/** 랭킹 방식 (T4-4, 서버 RankingMode). 리그 만들기·설정 창의 선택지 */
export const RANKING_MODES = [
  { value: 'WEEKLY_GAIN', label: '주간 상승량 랭킹', description: '이번 주(월요일부터)에 점수를 가장 많이 올린 순서' },
  { value: 'TIER', label: '티어 랭킹', description: '지금 티어가 높은 순서' },
]

/** 공개 여부 (T4-4, 서버 LeagueVisibility) */
export const VISIBILITIES = [
  { value: 'PRIVATE', label: '비공개', description: '초대 코드를 받은 사람만 들어올 수 있습니다' },
  { value: 'PUBLIC', label: '공개', description: '리그 찾기에 보이고, 누구나 둘러보고 참가할 수 있습니다' },
]

/** 새 리그의 기본 설정 (서버 기본값과 같음) */
export const DEFAULT_RANKING_MODE = 'WEEKLY_GAIN'
export const DEFAULT_VISIBILITY = 'PRIVATE'
