import { useCallback, useEffect, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { fetchWeeklyResult } from '../api/ranking.js'
import { rankingModeLabel } from '../constants.js'
import { formatWeekStart } from '../format.js'
import ErrorAlert from './ErrorAlert.jsx'
import RankingTable from './RankingTable.jsx'

/**
 * 지난 기록 (T4-13): 확정된 한 주의 순위표. 처음에는 가장 최근 확정된 주(보통 지난주)를 보여 준다.
 * - 위: "◀ 이전 주 | 11월 16일(월) ~ 11월 22일(일) · 주간 상승량 랭킹 | 다음 주 ▶". 앞·뒤 주가 없으면 버튼을 끈다
 * - 표는 이번 주와 같은 RankingTable(삭제 버튼·그래프 없음, 상승량 칸 제목 "그 주")
 * - 랭킹 방식은 확정할 때의 방식이다(그 뒤에 바꿔도 그대로)
 * - 아직 확정된 주가 없으면(404) 매주 월요일에 확정된다는 안내
 */
export default function WeeklyResultView({ leagueId }) {
  // null이면 가장 최근 확정된 주
  const [weekStart, setWeekStart] = useState(null)
  const [result, setResult] = useState(null)
  // 'loading' | 'ready' | 'empty' | 'error'
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      const data = await fetchWeeklyResult(leagueId, weekStart)
      setResult(data)
      setStatus('ready')
    } catch (err) {
      if (err?.response?.data?.code === 'WEEKLY_RESULT_NOT_FOUND') {
        setStatus('empty')
        return
      }
      setError(getErrorMessage(err))
      setStatus('error')
    }
  }, [leagueId, weekStart])

  useEffect(() => {
    load()
  }, [load])

  if (status === 'loading' && !result) {
    return <p className="py-6 text-center text-sm text-gray-500">불러오는 중…</p>
  }
  if (status === 'empty') {
    return (
      <p className="rounded-lg border border-dashed border-gray-300 p-6 text-center text-sm text-gray-500">
        아직 확정된 지난 기록이 없습니다. 매주 월요일에 지난주 결과가 확정됩니다.
      </p>
    )
  }
  if (status === 'error') {
    return <ErrorAlert message={`지난 기록을 불러오지 못했습니다: ${error}`} />
  }

  const navButton = 'rounded border border-gray-300 px-2 py-1 text-xs whitespace-nowrap hover:bg-gray-100 disabled:opacity-40 disabled:hover:bg-transparent'
  return (
    <div>
      <div className="mb-2 flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => setWeekStart(result.previousWeekStart)}
          disabled={!result.previousWeekStart}
          className={navButton}
        >
          ◀ 이전 주
        </button>
        <p className="text-center text-xs text-gray-600" aria-live="polite">
          <span className="font-semibold text-gray-800">
            {formatWeekStart(result.weekStart)} ~ {formatWeekStart(result.weekEnd)}
          </span>
          <span className="block sm:inline sm:before:content-['_·_']">{rankingModeLabel(result.rankingMode)}</span>
        </p>
        <button
          type="button"
          onClick={() => setWeekStart(result.nextWeekStart)}
          disabled={!result.nextWeekStart}
          className={navButton}
        >
          다음 주 ▶
        </button>
      </div>
      <RankingTable
        rankings={result.rankings}
        isOwner={false}
        deltaLabel="그 주"
        emptyMessage="그 주에는 등록된 플레이어가 없었습니다."
      />
    </div>
  )
}
