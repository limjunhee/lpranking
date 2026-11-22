import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// Vite 설정 (명세 §9.1, §9.2)
// - 개발 서버(npm run dev)는 5173번 포트에서 뜬다.
// - 화면에서 /api/... 로 보낸 요청은 Vite가 백엔드(localhost:8080)로 대신 전달한다(프록시).
//   브라우저 입장에서는 화면과 API가 같은 출처(localhost:5173)라서 CORS 설정도, withCredentials도 필요 없고
//   로그인 쿠키(httpOnly)도 그대로 오간다. 운영에서는 Nginx가 같은 역할을 한다(T3-8).
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    // 5173이 이미 쓰이고 있으면 다른 포트로 몰래 바꾸지 않고 오류를 낸다 (주소가 바뀌어 헷갈리지 않게)
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
