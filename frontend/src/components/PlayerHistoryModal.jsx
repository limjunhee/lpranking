import { lazy, Suspense, useEffect, useRef, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { fetchHistory } from '../api/ranking.js'
import { DAY_MS, seoulNowMillis, toSeoulMillis } from '../format.js'
import ErrorAlert from './ErrorAlert.jsx'

// Recharts는 덩치가 커서, 모달을 처음 열 때만 불러온다 (로그인·목록 화면을 가볍게)
const HistoryChart = lazy(() => import('./HistoryChart.jsx'))

/** 기간 버튼: 1일 / 7일 / 30일, 기본 7일 (사용자 결정. API는 90일까지 받지만 화면은 30일까지) */
const PERIODS = [1, 7, 30]
const DEFAULT_DAYS = 7

/**
 * 플레이어 이력 모달 (명세 §9.4 "랭킹 표의 행을 클릭하면 Recharts 꺾은선 그래프로 점수 변화 표시", T3-7).
 * - 데이터: 점수 이력 API(T3-2). 기간 시작 직전 기록이 시작점으로 맨 앞에 와서 게임을 안 한 기간도 그래프가 비지 않는다
 * - 오른쪽 끝: 마지막 기록에서 "지금"까지 선을 이어 준다(그 뒤로 바뀐 게 없다는 뜻이라 사실과 같다)
 * - 기록이 하나도 없으면 "수집된 플레이 기록이 없습니다." (사용자 결정)
 * - 닫기: ✕ 버튼, Esc, 창 바깥 클릭. 열리면 닫기 버튼에 초점, 닫으면 원래 누른 곳으로 초점을 돌려준다
 * - 열려 있는 동안 뒤 화면은 스크롤되지 않는다
 */
export default function PlayerHistoryModal({ leagueId, player, onClose }) {
  const [days, setDays] = useState(DEFAULT_DAYS)
  // 'loading' | 'ready' | 'error'
  const [status, setStatus] = useState('loading')
  const [history, setHistory] = useState([])
  const [error, setError] = useState('')
  const [range, setRange] = useState(null)
  const closeButtonRef = useRef(null)

  // 기간이 바뀌면 다시 불러온다. 빠르게 바꾸면 늦게 온 옛 응답은 버린다(cancelled)
  useEffect(() => {
    let cancelled = false
    setStatus('loading')
    fetchHistory(leagueId, player.playerId, days)
      .then((data) => {
        if (cancelled) {
          return
        }
        const to = seoulNowMillis()
        setHistory(data.history)
        setRange({ from: to - days * DAY_MS, to })
        setStatus('ready')
      })
      .catch((err) => {
        if (!cancelled) {
          setError(getErrorMessage(err))
          setStatus('error')
        }
      })
    return () => {
      cancelled = true
    }
  }, [leagueId, player.playerId, days])

  // Esc로 닫기, 뒤 화면 스크롤 막기, 초점 옮기고 돌려주기
  useEffect(() => {
    const previouslyFocused = document.activeElement
    closeButtonRef.current?.focus()
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onClose()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = previousOverflow
      previouslyFocused?.focus?.()
    }
  }, [onClose])

  // 그래프 점: 서버 기록 + 오른쪽 끝 "지금" 점(마지막 기록 그대로)
  const points = history.map((item) => ({ t: toSeoulMillis(item.capturedAt), score: item.score, tierDisplay: item.tierDisplay }))
  if (range && points.length > 0 && points[points.length - 1].t < range.to) {
    const last = points[points.length - 1]
    points.push({ ...last, t: range.to, isNow: true })
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-3 dark:bg-black/60"
      onMouseDown={(event) => {
        // 창 바깥(어두운 배경)을 누르면 닫는다. 창 안에서 시작한 드래그는 닫지 않는다
        if (event.target === event.currentTarget) {
          onClose()
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="history-title"
        className="w-full max-w-2xl rounded-lg bg-surface p-4 shadow-xl sm:p-5"
      >
        <div className="mb-3 flex items-start justify-between gap-3">
          <div>
            <h2 id="history-title" className="font-semibold break-words">{player.riotId}</h2>
            <p className="text-sm text-muted">현재 {player.tierDisplay}</p>
          </div>
          <button
            ref={closeButtonRef}
            type="button"
            onClick={onClose}
            aria-label="닫기"
            className="rounded px-2 py-1 text-muted hover:bg-surface-strong"
          >
            ✕
          </button>
        </div>

        <div role="group" aria-label="기간" className="mb-3 inline-flex rounded border border-line-strong text-sm">
          {PERIODS.map((period) => (
            <button
              key={period}
              type="button"
              aria-pressed={days === period}
              onClick={() => setDays(period)}
              className={`px-3 py-1 first:rounded-l last:rounded-r ${
                days === period ? 'bg-blue-600 text-white' : 'bg-surface hover:bg-surface-strong'
              }`}
            >
              {period}일
            </button>
          ))}
        </div>

        {status === 'loading' && <p className="py-16 text-center text-sm text-muted">불러오는 중…</p>}
        {status === 'error' && <ErrorAlert message={error} />}
        {status === 'ready' && points.length === 0 && (
          <p className="py-16 text-center text-sm text-muted">수집된 플레이 기록이 없습니다.</p>
        )}
        {status === 'ready' && points.length > 0 && (
          <Suspense fallback={<p className="py-16 text-center text-sm text-muted">그래프 불러오는 중…</p>}>
            <HistoryChart points={points} from={range.from} to={range.to} days={days} />
          </Suspense>
        )}
      </div>
    </div>
  )
}
