import client from './client.js'

// 랭킹 API (명세 §8.4)

/**
 * 주간 랭킹 (멤버만).
 * 응답: { weekStart, updatedAt, rankings: [{ rank, playerId, riotId, status, tierDisplay, tier, division, lp, score, weeklyDelta }] }
 * UNRANKED(배치 전)·PENDING(수집 중, 아직 한 번도 수집 안 됨)은 rank·weeklyDelta 등이 null이고 맨 뒤에 온다.
 */
export async function fetchRanking(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/ranking`)
  return data
}

/**
 * 점수 이력 (멤버만, 이 리그에 등록된 플레이어만, T3-2). days: 1~90 (화면은 1·7·30만 쓴다)
 * 응답: { playerId, riotId, history: [{ capturedAt, score, tierDisplay }] } — 시간순, 기간 시작점이 맨 앞
 */
export async function fetchHistory(leagueId, playerId, days) {
  const { data } = await client.get(`/leagues/${leagueId}/players/${playerId}/history`, { params: { days } })
  return data
}

/**
 * 지난 기록: 확정된 한 주의 순위표 (T4-13). weekStart("2026-11-16")가 없으면 가장 최근 확정된 주.
 * 응답: { weekStart, weekEnd, rankingMode, finalizedAt, rankings: [...이번 주 랭킹과 같은 모양], previousWeekStart, nextWeekStart }
 * 확정된 주가 아직 없으면 404 WEEKLY_RESULT_NOT_FOUND
 */
export async function fetchWeeklyResult(leagueId, weekStart) {
  const { data } = await client.get(`/leagues/${leagueId}/weekly-results`, {
    params: weekStart ? { weekStart } : undefined,
  })
  return data
}

/**
 * 명예의 전당 (T4-14). 응답: { champions: [{ playerId, riotId, wins, bestDelta }], best: { weekStart, weekEnd, riotId, weeklyDelta } | null,
 * weeks: [{ weekStart, weekEnd, winners: [{ playerId, riotId, weeklyDelta }] }] } — weeks는 최근 주부터, winners가 비면 우승자 없음
 */
export async function fetchHallOfFame(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/hall-of-fame`)
  return data
}
