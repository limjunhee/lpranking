// 화면 표시용 글자 만들기. 서버의 시각은 한국 시간 기준 "2026-11-22T19:07:20.994363" 형식(시간대 표시 없음)이다.

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

/** "2026-11-22T19:07:20.99" → { month, day, hour, minute, weekday }. 시간대 변환 없이 글자 그대로 읽는다 */
function parseLocalDateTime(text) {
  const [datePart, timePart = '00:00'] = text.split('T')
  const [year, month, day] = datePart.split('-').map(Number)
  const [hour, minute] = timePart.split(':').map(Number)
  // 요일만 계산에 Date를 쓴다 (UTC로 만들어 PC 시간대의 영향을 받지 않게)
  const weekday = WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()]
  return { month, day, hour, minute, weekday }
}

const pad = (n) => String(n).padStart(2, '0')

/** 마지막 갱신 시각: "11월 22일 19:07". 값이 없으면 null */
export function formatDateTime(text) {
  if (!text) {
    return null
  }
  const { month, day, hour, minute } = parseLocalDateTime(text)
  return `${month}월 ${day}일 ${pad(hour)}:${pad(minute)}`
}

/** 주 시작: "11월 16일(월)" */
export function formatWeekStart(text) {
  const { month, day, weekday } = parseLocalDateTime(text)
  return `${month}월 ${day}일(${weekday})`
}

/** 이번 주 상승량: +70 / -25 / 0, 배치 전(null)은 "-" */
export function formatDelta(delta) {
  if (delta === null || delta === undefined) {
    return '-'
  }
  return delta > 0 ? `+${delta}` : String(delta)
}
