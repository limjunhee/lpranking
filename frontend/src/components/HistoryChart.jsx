import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

import { formatAxisTime, formatTooltipTime, scoreAxis, scoreToTierLabel, timeTicks } from '../format.js'
import { useTheme } from '../hooks/useTheme.jsx'

/** 그래프 색 (T4-15): SVG 속성에는 CSS 변수를 쓸 수 없어 테마마다 값을 정해 둔다. 라이트는 예전 색 그대로 */
const CHART_COLORS = {
  light: { grid: '#e5e7eb', tick: '#6b7280', line: '#2563eb' },
  dark: { grid: '#273142', tick: '#94a3b8', line: '#60a5fa' },
}

/** 툴팁: "11월 20일 17:33 · 에메랄드 4 55LP" (명세 §9.4 "툴팁에 tierDisplay"). 오른쪽 끝 연장 점은 "지금" */
function HistoryTooltip({ active, payload }) {
  if (!active || !payload?.length) {
    return null
  }
  const point = payload[0].payload
  return (
    <div className="rounded border border-line bg-surface px-3 py-2 text-xs shadow">
      <div className="text-muted">{point.isNow ? '지금' : formatTooltipTime(point.t)}</div>
      <div className="font-semibold">{point.tierDisplay}</div>
    </div>
  )
}

/**
 * 점수 이력 꺾은선 그래프 (Recharts, 명세 §9.4). Recharts가 커서 이 파일만 모달을 처음 열 때 불러온다(React.lazy).
 *
 * - 가로축: 실제 시각 간격 그대로(type number). 눈금 글자만 날짜("11/20") 또는 1일 보기에서 시각("15:00")
 * - 선: 꺾은선(linear). 기록과 기록을 곧게 잇는다 (사용자 결정: 처음엔 계단 모양이었으나 보기 쉬운 꺾은선으로 변경).
 *   기록은 랭크가 바뀔 때만 저장되므로, 두 기록 사이가 멀면 실제로는 마지막 날에 바뀌었어도 서서히 오른 것처럼 보일 수 있다
 * - 동그라미는 항상 숨기고 선만. 마우스를 올린 곳에만 작은 점(activeDot)과 툴팁 (사용자 결정)
 * - 세로축: 점수 대신 티어 이름("에메랄드 4")
 *
 * points: [{ t(한국 벽시계 밀리초), score, tierDisplay, isNow? }], from·to: 가로축 범위, days: 1·7·30
 */
export default function HistoryChart({ points, from, to, days }) {
  const { domain, ticks } = scoreAxis(points.map((point) => point.score))
  const colors = CHART_COLORS[useTheme().theme]

  return (
    <div className="h-64 w-full sm:h-72">
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={points} margin={{ top: 8, right: 12, bottom: 4, left: 4 }}>
          <CartesianGrid stroke={colors.grid} strokeDasharray="3 3" />
          <XAxis
            dataKey="t"
            type="number"
            scale="time"
            domain={[from, to]}
            ticks={timeTicks(from, to, days)}
            tickFormatter={(value) => formatAxisTime(value, days)}
            tick={{ fontSize: 11, fill: colors.tick }}
            allowDataOverflow
          />
          <YAxis
            domain={domain}
            ticks={ticks}
            tickFormatter={scoreToTierLabel}
            tick={{ fontSize: 11, fill: colors.tick }}
            width={84}
            allowDataOverflow
          />
          <Tooltip content={<HistoryTooltip />} />
          <Line
            type="linear"
            dataKey="score"
            stroke={colors.line}
            strokeWidth={2}
            dot={false}
            activeDot={{ r: 4 }}
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </div>
  )
}
