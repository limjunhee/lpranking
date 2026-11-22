import { useState } from 'react'
import { Link, Outlet } from 'react-router'

import { useAuth } from '../hooks/useAuth.jsx'

/**
 * 로그인한 사람이 보는 페이지의 공통 틀: 위쪽 머리글(서비스 이름, 닉네임, 로그아웃) + 아래 내용(Outlet).
 * 로그아웃하면 로그인 상태가 지워지고, RequireAuth가 /login으로 보낸다.
 */
export default function AppLayout() {
  const { user, logout } = useAuth()
  const [loggingOut, setLoggingOut] = useState(false)

  const handleLogout = async () => {
    setLoggingOut(true)
    try {
      await logout()
    } finally {
      setLoggingOut(false)
    }
  }

  return (
    <div className="min-h-screen bg-gray-50 text-gray-900">
      <header className="border-b border-gray-200 bg-white">
        <div className="mx-auto flex max-w-4xl items-center justify-between px-4 py-3">
          <Link to="/" className="text-lg font-bold">
            LPRanking
          </Link>
          <div className="flex items-center gap-3 text-sm">
            <span>{user?.nickname}님</span>
            <button
              type="button"
              onClick={handleLogout}
              disabled={loggingOut}
              className="rounded border border-gray-300 px-3 py-1 hover:bg-gray-100 disabled:opacity-50"
            >
              로그아웃
            </button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-4xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  )
}
