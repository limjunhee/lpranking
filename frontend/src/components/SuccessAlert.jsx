/** 성공 안내 (예: "'우리 리그'를 만들었습니다. 초대 코드: LE5AZBJG"). role="status": 화면 낭독기가 조용히 읽어 준다 */
export default function SuccessAlert({ children }) {
  if (!children) {
    return null
  }
  return (
    <div role="status" className="mb-4 rounded border border-green-200 dark:border-green-400/30 bg-green-50 dark:bg-green-400/10 px-3 py-2 text-sm text-green-800 dark:text-green-200">
      {children}
    </div>
  )
}
