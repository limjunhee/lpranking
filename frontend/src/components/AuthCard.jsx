import RiotNotice from './RiotNotice.jsx'
import ThemeToggle from './ThemeToggle.jsx'

/**
 * 로그인·회원가입 화면의 공통 틀: 화면 가운데 카드 하나 (제목 + 내용). 오른쪽 위에 다크/라이트 전환(T4-15),
 * 카드 아래에 Riot 법적 고지(T4-16)
 */
export default function AuthCard({ title, children }) {
  return (
    <div className="relative flex min-h-screen flex-col items-center justify-center bg-page px-4 py-10 text-fg">
      <ThemeToggle className="absolute top-3 right-4 text-sm" />
      <div className="w-full max-w-sm rounded-lg border border-line bg-surface p-6 shadow-sm">
        <h1 className="mb-1 text-center text-2xl font-bold">LPRanking</h1>
        <p className="mb-6 text-center text-sm text-muted">{title}</p>
        {children}
      </div>
      <RiotNotice className="mt-6 max-w-sm" />
    </div>
  )
}
