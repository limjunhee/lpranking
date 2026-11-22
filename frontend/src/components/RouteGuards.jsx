import { Navigate, Outlet, useLocation } from 'react-router'

import { useAuth } from '../hooks/useAuth.jsx'
import LoadingScreen from './LoadingScreen.jsx'

/**
 * 로그인이 필요한 페이지 묶음 (명세 §9.3: /, /leagues/:leagueId).
 * 로그인 안 했으면 /login으로 보낸다. 원래 가려던 주소를 state.from에 담아 두어,
 * 로그인 화면(T3-4)이 로그인 후 그 주소로 돌려보낼 수 있게 한다.
 */
export function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <LoadingScreen />
  }
  if (status === 'anonymous') {
    return <Navigate to="/login" replace state={{ from: location }} />
  }
  return <Outlet />
}

/**
 * 로그인 안 한 사람만 보는 페이지 묶음 (/login, /signup).
 * 로그인 상태가 되면(이미 로그인했거나, 방금 로그인·가입에 성공하면) 여기서 페이지를 옮긴다:
 * RequireAuth가 담아 둔 원래 주소(state.from)가 있으면 그리로, 없으면 내 리그 목록(/)으로 (명세 §10 T3-4 "로그인 후 리그 목록으로").
 * 로그인 화면이 직접 이동하지 않고 여기 한 곳에서만 옮겨서, 두 번 이동하는 일이 없다.
 */
export function PublicOnly() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <LoadingScreen />
  }
  if (status === 'authenticated') {
    return <Navigate to={location.state?.from ?? '/'} replace />
  }
  return <Outlet />
}
