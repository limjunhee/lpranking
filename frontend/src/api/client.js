import axios from 'axios'

/**
 * 모든 API 호출이 쓰는 axios 인스턴스 (명세 §9.2).
 *
 * - baseURL '/api': 개발 중에는 Vite 프록시, 운영에서는 Nginx가 백엔드로 전달한다.
 *   화면과 같은 출처라 withCredentials 없이도 로그인 쿠키가 자동으로 붙는다.
 * - 토큰은 JS에서 다루지 않는다. 쿠키가 httpOnly라 읽을 수도 없다.
 */
const client = axios.create({
  baseURL: '/api',
})

/**
 * 401(로그인 필요)을 받았을 때 부를 함수. AuthProvider가 "로그인 상태를 지운다"를 등록한다.
 * 로그인 상태가 지워지면 로그인이 필요한 페이지가 알아서 /login으로 보낸다 (RequireAuth).
 */
let unauthorizedHandler = null

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler
}

/**
 * 401이 와도 "로그인이 풀렸다"로 보지 않는 요청.
 * - /auth/me: 앱 시작 때 로그인 상태를 묻는 요청이라, 401은 "로그인 안 함"이라는 정상 답이다
 * - /auth/login: 401은 "이메일 또는 비밀번호가 틀림"이라 화면에 메시지를 보여 줘야 한다
 */
const IGNORE_401_URLS = ['/auth/me', '/auth/login']

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const url = error.config?.url
    if (status === 401 && !IGNORE_401_URLS.includes(url) && unauthorizedHandler) {
      unauthorizedHandler()
    }
    return Promise.reject(error)
  },
)

/**
 * 에러에서 사용자에게 보여 줄 메시지를 꺼낸다 (명세 §9.2 "에러 응답의 message를 그대로 보여준다").
 * 백엔드는 모든 에러를 { code, message } 형식으로 보낸다. 응답이 없으면(서버가 꺼짐 등) 연결 실패로 안내한다.
 */
export function getErrorMessage(error) {
  const message = error?.response?.data?.message
  if (message) {
    return message
  }
  if (!error?.response) {
    return '서버와 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.'
  }
  return '알 수 없는 오류가 발생했습니다.'
}

export default client
