import client from './client.js'

// 리그 API (명세 §8.2)

/** 내 리그 목록 (리그장인 리그 포함, 참가한 순서). 각 항목: { id, name, rankingMode, visibility, isOwner, memberCount, playerCount } */
export async function fetchMyLeagues() {
  const { data } = await client.get('/leagues')
  return data
}

/**
 * 리그 생성. settings: { name, rankingMode, visibility } (T4-4. rankingMode·visibility를 빼면 서버 기본값)
 * 응답: { id, name, rankingMode, visibility, inviteCode, isOwner, memberCount, playerCount }
 */
export async function createLeague(settings) {
  const { data } = await client.post('/leagues', settings)
  return data
}

/** 리그 설정 변경 (리그장만, T4-4). settings: { name, rankingMode, visibility } 모두. 응답: 리그 상세 */
export async function updateLeagueSettings(leagueId, settings) {
  const { data } = await client.put(`/leagues/${leagueId}/settings`, settings)
  return data
}

/** 초대 코드로 참가. 응답: 리그 상세 { id, name, inviteCode, isOwner, memberCount, players } */
export async function joinLeague(inviteCode) {
  const { data } = await client.post('/leagues/join', { inviteCode })
  return data
}

/**
 * 리그 상세 (멤버, 또는 공개 리그면 누구나 읽기 전용, T4-5).
 * 응답: { id, name, rankingMode, visibility, inviteCode(멤버가 아니면 null), isOwner, isMember, memberCount, players: [{ playerId, riotId }] }
 */
export async function fetchLeague(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}`)
  return data
}

/**
 * 리그 찾기: 공개 리그 목록 (T4-5). 최신순, 한 페이지 20개, page는 0부터, q는 이름 검색(없으면 전체).
 * 응답: { leagues: [{ id, name, rankingMode, ownerNickname, memberCount, playerCount, createdAt, joined }], page, size, totalElements, totalPages }
 */
export async function fetchPublicLeagues({ q, page }) {
  const params = { page }
  if (q) {
    params.q = q
  }
  const { data } = await client.get('/leagues/public', { params })
  return data
}

/** 공개 리그 바로 참가 (T4-5). 초대 코드 없이. 응답: 리그 상세 */
export async function joinPublicLeague(leagueId) {
  const { data } = await client.post(`/leagues/${leagueId}/join`)
  return data
}

/** 리그 나가기 (T4-5, 멤버만. 리그장은 나갈 수 없음). 내가 등록한 Riot ID는 리그에 남는다 */
export async function leaveLeague(leagueId) {
  await client.delete(`/leagues/${leagueId}/members/me`)
}

/** 리그 삭제 (리그장만). 플레이어 등록·참가 기록도 함께 지워진다 */
export async function deleteLeague(leagueId) {
  await client.delete(`/leagues/${leagueId}`)
}

// 플레이어 API (명세 §8.3)

/** Riot ID 등록 (멤버만, 리그당 20명). 서버가 Riot에 물어보므로 몇 초 걸릴 수 있다. 응답: { playerId, riotId } */
export async function registerPlayer(leagueId, gameName, tagLine) {
  const { data } = await client.post(`/leagues/${leagueId}/players`, { gameName, tagLine })
  return data
}

/** 등록 해제 (리그장만). 플레이어의 랭크 기록은 남는다 */
export async function removePlayer(leagueId, playerId) {
  await client.delete(`/leagues/${leagueId}/players/${playerId}`)
}
