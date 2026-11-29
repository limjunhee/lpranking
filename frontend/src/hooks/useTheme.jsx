import { createContext, useCallback, useContext, useMemo, useState } from 'react'

/**
 * 다크 / 라이트 모드 (T4-15).
 * - 기본은 다크. 사용자가 고르면 이 브라우저에 기억한다(localStorage, 계정에는 저장하지 않음)
 * - 실제 적용은 <html class="dark">. 첫 화면은 index.html의 스크립트가 먼저 붙여 깜빡임이 없고,
 *   여기서는 그 상태를 읽어 시작한 뒤 바꿀 때만 고친다
 * - 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)이면 기억만 못 하고 전환은 된다
 */
export const THEME_STORAGE_KEY = 'lpranking-theme'

const ThemeContext = createContext(null)

function currentTheme() {
  return document.documentElement.classList.contains('dark') ? 'dark' : 'light'
}

export function ThemeProvider({ children }) {
  const [theme, setTheme] = useState(currentTheme)

  const toggleTheme = useCallback(() => {
    setTheme((previous) => {
      const next = previous === 'dark' ? 'light' : 'dark'
      document.documentElement.classList.toggle('dark', next === 'dark')
      try {
        localStorage.setItem(THEME_STORAGE_KEY, next)
      } catch {
        // 기억하지 못해도 이번 방문 동안은 바뀐 상태로 쓴다
      }
      return next
    })
  }, [])

  const value = useMemo(() => ({ theme, toggleTheme }), [theme, toggleTheme])
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}

export function useTheme() {
  const context = useContext(ThemeContext)
  if (!context) {
    throw new Error('useTheme은 ThemeProvider 안에서만 쓸 수 있습니다.')
  }
  return context
}
