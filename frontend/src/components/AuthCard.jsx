/** 로그인·회원가입 화면의 공통 틀: 화면 가운데 카드 하나 (제목 + 내용) */
export default function AuthCard({ title, children }) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-50 px-4 text-gray-900">
      <div className="w-full max-w-sm rounded-lg border border-gray-200 bg-white p-6 shadow-sm">
        <h1 className="mb-1 text-center text-2xl font-bold">LPRanking</h1>
        <p className="mb-6 text-center text-sm text-gray-500">{title}</p>
        {children}
      </div>
    </div>
  )
}
