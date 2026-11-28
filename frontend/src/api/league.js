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

/** 초대 코드 새로 만들기 (T4-12, 리그장만). 응답: { inviteCode } 예전 코드는 바로 쓸 수 없게 된다 */
export async function regenerateInviteCode(leagueId) {
  const { data } = await client.post(`/leagues/${leagueId}/invite-code`)
  return data
}

/** 리그장 넘기기 (T4-9, 리그장만). 받는 사람은 이 리그의 멤버여야 한다. 나는 일반 멤버로 남는다 */
export async function transferOwnership(leagueId, userId) {
  await client.put(`/leagues/${leagueId}/owner`, { userId })
}

/** 멤버 내보내기 (T4-7, 리그장만). 그 사람이 등록한 Riot ID는 리그에 남는다 */
export async function kickMember(leagueId, userId, ban = false) {
  await client.delete(`/leagues/${leagueId}/members/${userId}`, { params: ban ? { ban: true } : undefined })
}

/** 차단 목록 (T4-11, 리그장만). 응답: [{ userId, nickname, bannedAt }] 먼저 차단한 순서 */
export async function fetchBans(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/bans`)
  return data
}

/** 차단 해제 (T4-11, 리그장만). 해제하면 다시 참가할 수 있다 */
export async function unbanMember(leagueId, userId) {
  await client.delete(`/leagues/${leagueId}/bans/${userId}`)
}

/** 리그 멤버 목록 (T4-6, 멤버만). 응답: [{ userId, nickname, owner, joinedAt }] 리그장이 맨 앞 */
export async function fetchMembers(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/members`)
  return data
}

/** 대기 중인 참가 신청 목록 (T4-6, 리그장만). 응답: [{ requestId, userId, nickname, requestedAt }] */
export async function fetchJoinRequests(leagueId) {
  const { data } = await client.get(`/leagues/${leagueId}/join-requests`)
  return data
}

/** 참가 신청 (T4-6, 승인 후 참가 공개 리그) */
export async function requestJoin(leagueId) {
  const { data } = await client.post(`/leagues/${leagueId}/join-requests`)
  return data
}

/** 내 참가 신청 취소 (T4-6) */
export async function cancelJoinRequest(leagueId) {
  await client.delete(`/leagues/${leagueId}/join-requests/me`)
}

/** 참가 신청 승인·거절 (T4-6, 리그장만) */
export async function approveJoinRequest(leagueId, requestId) {
  await client.post(`/leagues/${leagueId}/join-requests/${requestId}/approve`)
}

export async function rejectJoinRequest(leagueId, requestId) {
  await client.delete(`/leagues/${leagueId}/join-requests/${requestId}`)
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
