import client from './client.js'

// 랭킹 API (명세 §8.4)

/**
 * 주간 랭킹 (멤버만).
 * 응답: { weekStart, updatedAt, rankings: [{ rank, playerId, riotId, status, tierDisplay, tier, division, lp, score, weeklyDelta }] }
 * UNRANKED(배치 전)는 rank·weeklyDelta 등이 null이고 맨 뒤에 온다.
 */
export async function fetchRanking(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/ranking`)
  return data
}
