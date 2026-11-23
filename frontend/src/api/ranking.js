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
