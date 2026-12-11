// 백엔드 설정과 맞춘 숫자 (application.properties의 lpranking.league.*). 바꾸면 여기도 같이 바꾼다.

/** 한 사람이 리그장인 리그 최대 수 (lpranking.league.max-owned-leagues) */
export const MAX_OWNED_LEAGUES = 5

/** 리그 하나에 등록할 수 있는 플레이어 최대 수 (lpranking.league.max-players) */
export const MAX_PLAYERS_PER_LEAGUE = 20

/** 리그 이름 최대 길이 (LeagueCreateRequest @Size(max = 30)) */
export const LEAGUE_NAME_MAX = 30

/**
 * 랭킹 방식 (T4-4, 서버 RankingMode). 리그 만들기·설정 창의 선택지, 배지, 리그 상세의 표 제목이 모두 이 label을 쓴다
 * (이름이 서로 어긋나지 않게 한 곳에서만 정한다, 사용자 결정: "주간 상승량 랭킹" / "티어 랭킹")
 */
export const RANKING_MODES = [
  { value: 'WEEKLY_GAIN', label: '주간 상승량 랭킹', description: '이번 주(월요일부터)에 점수를 가장 많이 올린 순서' },
  { value: 'TIER', label: '티어 랭킹', description: '지금 티어가 높은 순서' },
]

/** 공개 여부 (T4-4, 서버 LeagueVisibility) */
export const VISIBILITIES = [
  { value: 'PRIVATE', label: '비공개', description: '초대 코드를 받은 유저만 들어올 수 있습니다' },
  { value: 'PUBLIC', label: '공개', description: '리그 찾기에 보이고, 누구나 둘러보고 참가할 수 있습니다' },
]

/** 랭킹 방식 이름: rankingModeLabel('TIER') → "티어 랭킹". 모르는 값이면 주간 상승량 랭킹 */
export function rankingModeLabel(mode) {
  return (RANKING_MODES.find((option) => option.value === mode) ?? RANKING_MODES[0]).label
}

/** 공개 리그의 참가 방식 (T4-6, 서버 JoinPolicy). 공개를 고를 때만 설정 창에 나온다 */
export const JOIN_POLICIES = [
  { value: 'OPEN', label: '자유 참가', description: '누구나 "참가하기"로 바로 들어옵니다' },
  { value: 'APPROVAL', label: '승인 후 참가', description: '"참가 신청"을 받고 리그장이 승인하면 들어옵니다. 초대 코드는 언제나 바로 들어옵니다' },
]

/**
 * 티어 엠블럼 그림 (T4-16). Riot 개발자 문서의 공식 파일(ranked-emblems-latest.zip)에서 10개 티어만
 * 빈 여백을 잘라 높이 48px WebP로 줄여 public/tiers/에 두었다(한 장 3KB 안팎).
 * 이름은 서버 Tier enum을 소문자로 한 것: tierEmblemSrc('EMERALD') → "/tiers/emerald.webp". 모르는 티어면 null(그림 없이 글자만)
 */
const TIER_EMBLEMS = new Set([
  'IRON', 'BRONZE', 'SILVER', 'GOLD', 'PLATINUM', 'EMERALD', 'DIAMOND', 'MASTER', 'GRANDMASTER', 'CHALLENGER',
])

export function tierEmblemSrc(tier) {
  return TIER_EMBLEMS.has(tier) ? `${import.meta.env.BASE_URL}tiers/${tier.toLowerCase()}.webp` : null
}

/**
 * 외부 전적 검색 사이트 (T4-17). 우리 서비스는 한국 서버만 다루므로 kr 고정.
 * 주소 형식은 2026-12-10에 실제 계정으로 열어 확인했다:
 *   OP.GG  https://op.gg/lol/summoners/kr/{이름}-{태그}
 *   LOL.PS https://lol.ps/summoner/{이름}_{태그}
 * 이름에 띄어쓰기·한글이 있어도 되게 encodeURIComponent로 바꿔 넣는다.
 * recordLinks('Hide on bush#KR1') → [{ label: 'OP.GG', href: … }, { label: 'LOL.PS', href: … }]. "#"이 없으면 빈 배열
 */
export function recordLinks(riotId) {
  const at = riotId?.lastIndexOf('#') ?? -1
  if (at <= 0 || at === riotId.length - 1) {
    return []
  }
  const name = encodeURIComponent(riotId.slice(0, at))
  const tag = encodeURIComponent(riotId.slice(at + 1))
  return [
    { label: 'OP.GG', href: `https://op.gg/lol/summoners/kr/${name}-${tag}` },
    { label: 'LOL.PS', href: `https://lol.ps/summoner/${name}_${tag}` },
  ]
}

/** 새 리그의 기본 설정 (서버 기본값과 같음) */
export const DEFAULT_RANKING_MODE = 'WEEKLY_GAIN'
export const DEFAULT_VISIBILITY = 'PRIVATE'
export const DEFAULT_JOIN_POLICY = 'OPEN'
