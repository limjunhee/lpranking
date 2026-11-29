import { useCallback, useEffect, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { fetchHallOfFame } from '../api/ranking.js'
import { formatDelta, formatWeekStart } from '../format.js'
import ErrorAlert from './ErrorAlert.jsx'

const MEDALS = ['🥇', '🥈', '🥉']

/**
 * 명예의 전당 (T4-14): 확정된 주 결과에서 주간 상승량 1위를 모아 보여 준다.
 * - 역대 최고 상승(한 줄, 노란 카드)
 * - 우승 횟수: 횟수 → 최고 상승량 순, 위 세 명은 메달. 이름은 지금 Riot ID
 * - 주간 우승 기록: 최근 주부터. 공동 우승이면 여럿, 아무도 오르지 않은 주는 "우승자 없음". 이름은 그 주의 Riot ID
 * - 확정된 주가 없으면 매주 월요일에 기록된다는 안내
 */
export default function HallOfFameView({ leagueId }) {
  const [data, setData] = useState(null)
  // 'loading' | 'ready' | 'error'
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      setData(await fetchHallOfFame(leagueId))
      setStatus('ready')
    } catch (err) {
      setError(getErrorMessage(err))
      setStatus('error')
    }
  }, [leagueId])

  useEffect(() => {
    load()
  }, [load])

  if (status === 'loading') {
    return <p className="py-6 text-center text-sm text-muted">불러오는 중…</p>
  }
  if (status === 'error') {
    return <ErrorAlert message={`명예의 전당을 불러오지 못했습니다: ${error}`} />
  }
  if (data.weeks.length === 0) {
    return (
      <p className="rounded-lg border border-dashed border-line-strong p-6 text-center text-sm text-muted">
        아직 기록이 없습니다. 매주 월요일에 지난주 1위가 기록됩니다.
      </p>
    )
  }

  const period = (start, end) => `${formatWeekStart(start)} ~ ${formatWeekStart(end)}`

  return (
    <div className="space-y-5">
      {data.best && (
        <div className="rounded-lg border border-amber-200 dark:border-amber-400/30 bg-amber-50 dark:bg-amber-400/10 px-4 py-3">
          <p className="text-xs font-semibold text-amber-700 dark:text-amber-300">역대 최고 상승</p>
          <p className="mt-1 text-sm">
            <span className="mr-1 text-lg font-bold text-green-600 dark:text-green-400">{formatDelta(data.best.weeklyDelta)}</span>
            <strong className="break-all">{data.best.riotId}</strong>
          </p>
          <p className="text-xs text-muted">{period(data.best.weekStart, data.best.weekEnd)}</p>
        </div>
      )}

      <section aria-labelledby="hall-champions">
        <h3 id="hall-champions" className="mb-1 text-sm font-semibold">우승 횟수</h3>
        {data.champions.length === 0 ? (
          <p className="text-sm text-muted">아직 우승자가 없습니다.</p>
        ) : (
          <ol className="divide-y divide-line-soft rounded-lg border border-line bg-surface shadow-sm">
            {data.champions.map((champion, index) => (
              <li key={champion.playerId} className="flex items-center gap-3 px-3 py-2 text-sm">
                <span className="w-6 shrink-0 text-center font-semibold" aria-label={`${index + 1}위`}>
                  {MEDALS[index] ?? index + 1}
                </span>
                <span className="min-w-0 flex-1 break-words">{champion.riotId}</span>
                <span className="shrink-0 text-right whitespace-nowrap">
                  <strong>{champion.wins}회</strong>
                  <span className="ml-2 text-xs text-muted">최고 {formatDelta(champion.bestDelta)}</span>
                </span>
              </li>
            ))}
          </ol>
        )}
      </section>

      <section aria-labelledby="hall-weeks">
        <h3 id="hall-weeks" className="mb-1 text-sm font-semibold">주간 우승 기록</h3>
        <ul className="divide-y divide-line-soft rounded-lg border border-line bg-surface shadow-sm">
          {data.weeks.map((week) => (
            <li key={week.weekStart} className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5 px-3 py-2 text-sm">
              <span className="text-xs whitespace-nowrap text-muted">{period(week.weekStart, week.weekEnd)}</span>
              {week.winners.length === 0 ? (
                <span className="text-subtle">우승자 없음</span>
              ) : (
                <span className="text-right">
                  {week.winners.map((winner, index) => (
                    <span key={winner.playerId}>
                      {index > 0 && <span className="text-subtle"> · </span>}
                      <span className="break-all">{winner.riotId}</span>
                      <span className="ml-1 font-semibold text-green-600 dark:text-green-400">{formatDelta(winner.weeklyDelta)}</span>
                    </span>
                  ))}
                  {week.winners.length > 1 && <span className="ml-1 text-xs text-muted">(공동)</span>}
                </span>
              )}
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
