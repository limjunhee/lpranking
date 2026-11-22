import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'

import App from './App.jsx'
import { AuthProvider } from './hooks/useAuth.jsx'
import './index.css'

// 앱 시작점
// - BrowserRouter: 주소(URL)에 따라 보여 줄 페이지를 바꾼다 (react-router)
// - AuthProvider: 앱이 켜질 때 로그인 상태를 확인하고, 모든 화면이 useAuth()로 꺼내 쓰게 한다
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <App />
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
)
