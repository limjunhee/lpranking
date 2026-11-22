/** 서버가 돌려준 오류 메시지(예: "이메일 또는 비밀번호가 올바르지 않습니다.")를 폼 위에 보여 준다 */
export default function ErrorAlert({ message }) {
  if (!message) {
    return null
  }
  return (
    <div role="alert" className="mb-4 rounded border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
      {message}
    </div>
  )
}
