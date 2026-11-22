import { Link } from 'react-router'

/**
 * 회원가입 페이지 (명세 §9.3 /signup). 실제 가입 폼은 T3-4에서 만든다.
 * T3-3에서는 페이지 이동 확인용 임시 화면이다.
 */
export default function SignupPage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-50 px-4">
      <div className="w-full max-w-sm rounded-lg border border-gray-200 bg-white p-6 text-center">
        <h1 className="mb-2 text-xl font-bold">회원가입</h1>
        <p className="mb-4 text-sm text-gray-500">회원가입 화면은 T3-4에서 만듭니다.</p>
        <Link to="/login" className="text-sm text-blue-600 hover:underline">
          로그인으로
        </Link>
      </div>
    </div>
  )
}
