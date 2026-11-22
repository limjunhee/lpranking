import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'

import * as authApi from '../api/auth.js'
import { setUnauthorizedHandler } from '../api/client.js'

/**
 * 로그인 상태 (명세 §9.2 "앱 시작 시 GET /api/auth/me로 로그인 상태를 확인한다").
 *
 * status
 * - 'loading': 앱이 막 켜져서 /auth/me 응답을 기다리는 중. 이때는 어떤 페이지로도 보내지 않는다
 *   (로그인한 사람이 로그인 화면을 잠깐 보는 깜빡임을 막기 위해)
 * - 'authenticated': 로그인함. user = { id, email, nickname }
 * - 'anonymous': 로그인 안 함 (또는 로그인이 풀림)
 *
 * 토큰은 다루지 않는다. 로그인 쿠키는 httpOnly라 JS가 읽을 수 없고, 서버에 물어봐서만 상태를 안다.
 */
const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [status, setStatus] = useState('loading')

  const clearUser = useCallback(() => {
    setUser(null)
    setStatus('anonymous')
  }, [])

  // 앱 시작 때 한 번: 쿠키가 살아 있으면 내 정보가 오고, 아니면 401
  useEffect(() => {
    let cancelled = false
    authApi.fetchMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me)
          setStatus('authenticated')
        }
      })
      .catch(() => {
        // 401(로그인 안 함)뿐 아니라 서버가 꺼져 있어도 "로그인 안 함"으로 보고 로그인 화면을 보여 준다
        if (!cancelled) {
          clearUser()
        }
      })
    return () => {
      cancelled = true
    }
  }, [clearUser])

  // 다른 API가 401을 받으면(쿠키 만료 등) 로그인 상태를 지운다 → 보호된 페이지가 /login으로 보낸다
  useEffect(() => {
    setUnauthorizedHandler(clearUser)
    return () => setUnauthorizedHandler(null)
  }, [clearUser])

  /** 로그인 성공 시 회원 정보를 돌려준다. 실패하면 에러를 그대로 던진다(화면이 message를 보여 줌) */
  const login = useCallback(async (email, password) => {
    const me = await authApi.login(email, password)
    setUser(me)
    setStatus('authenticated')
    return me
  }, [])

  /**
   * 회원가입 후 바로 로그인한다 (T3-4). 가입 API는 로그인 쿠키를 주지 않으므로 같은 이메일·비밀번호로 로그인을 한 번 더 부른다.
   * 가입이 실패하면 그 에러를, 가입은 됐는데 로그인이 실패하면 signedUp 표시를 붙인 에러를 던진다(화면이 로그인 화면으로 안내).
   */
  const signup = useCallback(async (email, password, nickname) => {
    await authApi.signup(email, password, nickname)
    try {
      return await login(email, password)
    } catch (error) {
      error.signedUp = true
      throw error
    }
  }, [login])

  /** 로그아웃: 서버 요청이 실패해도(이미 로그인이 풀린 경우 등) 화면의 로그인 상태는 지운다 */
  const logout = useCallback(async () => {
    try {
      await authApi.logout()
    } finally {
      clearUser()
    }
  }, [clearUser])

  const value = useMemo(
    () => ({ user, status, login, signup, logout }),
    [user, status, login, signup, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

/** 어느 화면에서든 const { user, status, login, signup, logout } = useAuth() 로 꺼내 쓴다 */
export function useAuth() {
  const context = useContext(AuthContext)
  if (context === null) {
    throw new Error('useAuth는 AuthProvider 안에서만 쓸 수 있습니다')
  }
  return context
}
