import { Navigate, Route, Routes } from 'react-router'

import AppLayout from './components/AppLayout.jsx'
import { PublicOnly, RequireAuth } from './components/RouteGuards.jsx'
import LeagueDetailPage from './pages/LeagueDetailPage.jsx'
import LeagueFindPage from './pages/LeagueFindPage.jsx'
import LeagueListPage from './pages/LeagueListPage.jsx'
import LoginPage from './pages/LoginPage.jsx'
import SignupPage from './pages/SignupPage.jsx'

/**
 * 라우트 (명세 §9.3)
 * | 경로                | 페이지       | 로그인 필요 |
 * | /login, /signup    | 로그인·회원가입 | X (로그인했으면 / 로 보냄) |
 * | /, /leagues/:id    | 내 리그 목록, 리그 상세 | O (안 했으면 /login 으로 보냄) |
 * 없는 주소는 / 로 보낸다 (로그인 안 했으면 다시 /login).
 */
export default function App() {
  return (
    <Routes>
      <Route element={<PublicOnly />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignupPage />} />
      </Route>

      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route path="/" element={<LeagueListPage />} />
          <Route path="/leagues/find" element={<LeagueFindPage />} />
          <Route path="/leagues/:leagueId" element={<LeagueDetailPage />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
