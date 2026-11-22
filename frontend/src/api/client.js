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

const CONNECTION_FAILED_MESSAGE = '서버와 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.'

/**
 * 백엔드에 닿지 못했을 때 중간 서버(개발: Vite 프록시, 운영: Nginx)가 대신 돌려주는 상태 코드.
 * 백엔드가 꺼져 있어도 브라우저와 중간 서버의 연결은 살아 있어서 "응답 없음"이 아니라 이 코드가 온다 (트러블슈팅 T3-3 #1).
 */
const GATEWAY_ERROR_STATUSES = [502, 503, 504]

/**
 * 에러에서 사용자에게 보여 줄 메시지를 꺼낸다 (명세 §9.2 "에러 응답의 message를 그대로 보여준다").
 * - 백엔드는 모든 에러를 { code, message } 형식으로 보낸다 → 그 message (백엔드의 503 RIOT_RATE_LIMITED도 여기)
 * - 응답이 아예 없거나, 중간 서버의 502·503·504(message 없음)면 → 연결 실패 안내
 */
export function getErrorMessage(error) {
  const message = error?.response?.data?.message
  if (message) {
    return message
  }
  const status = error?.response?.status
  if (!error?.response || GATEWAY_ERROR_STATUSES.includes(status)) {
    return CONNECTION_FAILED_MESSAGE
  }
  return '알 수 없는 오류가 발생했습니다.'
}

export default client
