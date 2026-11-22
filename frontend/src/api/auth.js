import client from './client.js'

// 인증 API (명세 §8.1). 응답의 회원 정보는 { id, email, nickname }

/** 내 정보. 로그인 안 했으면 401 */
export async function fetchMe() {
  const { data } = await client.get('/auth/me')
  return data
}

/** 로그인. 성공하면 서버가 로그인 쿠키를 심어 준다 */
export async function login(email, password) {
  const { data } = await client.post('/auth/login', { email, password })
  return data
}

/** 로그아웃. 서버가 로그인 쿠키를 지운다 */
export async function logout() {
  await client.post('/auth/logout')
}

/** 회원가입 (로그인까지 하지는 않는다) */
export async function signup(email, password, nickname) {
  const { data } = await client.post('/auth/signup', { email, password, nickname })
  return data
}
