import { useTheme } from '../hooks/useTheme.jsx'

/**
 * 다크 / 라이트 전환 버튼 (T4-15). 머리말(로그아웃 옆)과 로그인·회원가입 화면 오른쪽 위에 둔다.
 * 아이콘은 "누르면 바뀔 모드"가 아니라 "지금 모드"를 보여 준다: 다크면 🌙, 라이트면 ☀️.
 * 화면 낭독기에는 누르면 무엇이 되는지 읽어 준다.
 */
export default function ThemeToggle({ className = '' }) {
  const { theme, toggleTheme } = useTheme()
  const dark = theme === 'dark'
  return (
    <button
      type="button"
      onClick={toggleTheme}
      aria-label={dark ? '라이트 모드로 바꾸기' : '다크 모드로 바꾸기'}
      title={dark ? '라이트 모드로 바꾸기' : '다크 모드로 바꾸기'}
      className={`rounded border border-line-strong px-2 py-1 leading-none hover:bg-surface-strong ${className}`}
    >
      <span aria-hidden="true">{dark ? '🌙' : '☀️'}</span>
    </button>
  )
}
