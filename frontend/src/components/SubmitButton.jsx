/**
 * 폼 제출 버튼. 요청을 보내는 동안(loading)은 눌리지 않게 막고 문구를 바꾼다.
 * 버튼을 여러 번 눌러 요청이 여러 번 가는 일(트러블슈팅 T3-1 #3)을 막는다.
 */
export default function SubmitButton({ loading, loadingText, children }) {
  return (
    <button
      type="submit"
      disabled={loading}
      className="w-full rounded bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
    >
      {loading ? loadingText : children}
    </button>
  )
}
