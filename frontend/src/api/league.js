import client from './client.js'

// 리그 API (명세 §8.2)

/** 내 리그 목록 (리그장인 리그 포함, 참가한 순서). 각 항목: { id, name, isOwner, memberCount, playerCount } */
export async function fetchMyLeagues() {
  const { data } = await client.get('/leagues')
  return data
}

/** 리그 생성. 응답: { id, name, inviteCode, isOwner, memberCount, playerCount } */
export async function createLeague(name) {
  const { data } = await client.post('/leagues', { name })
  return data
}

/** 초대 코드로 참가. 응답: 리그 상세 { id, name, inviteCode, isOwner, memberCount, players } */
export async function joinLeague(inviteCode) {
  const { data } = await client.post('/leagues/join', { inviteCode })
  return data
}
