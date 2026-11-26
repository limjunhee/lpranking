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

/** 날짜만: "2026년 11월 25일" (리그 찾기의 만든 날, T4-5). 값이 없으면 null */
export function formatDate(text) {
  if (!text) {
    return null
  }
  const [year] = text.split('-').map(Number)
  const { month, day } = parseLocalDateTime(text)
  return `${year}년 ${month}월 ${day}일`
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

// ===== 이력 그래프용 (T3-7) =====
// 시각은 "한국 벽시계 숫자를 UTC인 것처럼" 밀리초로 바꿔 다룬다. 그러면 PC 시간대와 관계없이
// 서버 시각(시간대 표시 없는 한국 시간)과 "지금"(한국 시간)을 같은 기준으로 비교·표시할 수 있다.

const HOUR_MS = 60 * 60 * 1000
export const DAY_MS = 24 * HOUR_MS

/** "2026-11-20T17:33:03.37" → 한국 벽시계 기준 밀리초 */
export function toSeoulMillis(text) {
  const [datePart, timePart = '00:00:00'] = text.split('T')
  const [year, month, day] = datePart.split('-').map(Number)
  const [hour, minute, second = 0] = timePart.split(':').map(Number)
  return Date.UTC(year, month - 1, day, hour, minute, Math.floor(second))
}

/** 지금 이 순간의 한국 벽시계 기준 밀리초 */
export function seoulNowMillis() {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
    }).formatToParts(new Date()).map((part) => [part.type, part.value]),
  )
  return Date.UTC(+parts.year, +parts.month - 1, +parts.day, +parts.hour, +parts.minute, +parts.second)
}

/** 가로축 눈금 글자: 1일 보기는 "15:00", 그 밖에는 "11/20" */
export function formatAxisTime(millis, days) {
  const d = new Date(millis)
  return days === 1 ? `${pad(d.getUTCHours())}:00` : `${d.getUTCMonth() + 1}/${d.getUTCDate()}`
}

/** 툴팁 시각: "11월 20일 17:33" */
export function formatTooltipTime(millis) {
  const d = new Date(millis)
  return `${d.getUTCMonth() + 1}월 ${d.getUTCDate()}일 ${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}`
}

/** 가로축 눈금 위치: 1일은 3시간마다, 7일은 하루마다, 30일은 5일마다 (자정·정각에 맞춤) */
export function timeTicks(from, to, days) {
  const step = days === 1 ? 3 * HOUR_MS : days <= 7 ? DAY_MS : 5 * DAY_MS
  const ticks = []
  for (let t = Math.ceil(from / step) * step; t <= to; t += step) {
    ticks.push(t)
  }
  return ticks
}

// 백엔드 Tier 순서와 같아야 한다 (점수 = 티어 순번 × 400 + 디비전 + LP, 명세 §7.1)
const TIER_NAMES = ['아이언', '브론즈', '실버', '골드', '플래티넘', '에메랄드', '다이아몬드']
const MASTER_BASE_SCORE = TIER_NAMES.length * 400

/**
 * 세로축 눈금 글자: 점수를 티어 이름으로. 2000 → "에메랄드 4", 2300 → "에메랄드 1", 2800 → "마스터", 3000 → "마스터 +200".
 * 마스터 이상은 LP가 이어져서 점수만으로 그마·챌린저를 나눌 수 없으므로 "마스터 +N"으로 쓴다.
 */
export function scoreToTierLabel(score) {
  if (score >= MASTER_BASE_SCORE) {
    const over = score - MASTER_BASE_SCORE
    return over === 0 ? '마스터' : `마스터 +${over}`
  }
  const tierIndex = Math.floor(score / 400)
  const division = 4 - Math.floor((score % 400) / 100)
  return `${TIER_NAMES[tierIndex]} ${division}`
}

/** 세로축 범위와 눈금: 위아래로 조금 여유를 두고 100점 단위로 맞춘다. 범위가 넓으면 눈금 간격을 넓힌다 */
export function scoreAxis(scores) {
  const min = Math.max(0, Math.floor((Math.min(...scores) - 50) / 100) * 100)
  const max = Math.ceil((Math.max(...scores) + 50) / 100) * 100
  const range = max - min
  const step = range <= 600 ? 100 : range <= 1200 ? 200 : 400
  const ticks = []
  for (let s = Math.ceil(min / step) * step; s <= max; s += step) {
    ticks.push(s)
  }
  return { domain: [min, max], ticks }
}

// ===== 조사 (T3-7 이후, 등록 안내 문구) =====

// 숫자를 읽었을 때 받침이 있는지: 0(영) 1(일) 3(삼) 6(육) 7(칠) 8(팔)은 받침 있음
const DIGIT_HAS_FINAL = { 0: true, 1: true, 2: false, 3: true, 4: false, 5: false, 6: true, 7: true, 8: true, 9: false }
// 영문 알파벳 이름을 읽었을 때 받침이 있는 글자: L(엘) M(엠) N(엔) R(알)
const LETTERS_WITH_FINAL = new Set(['L', 'M', 'N', 'R'])

/**
 * 목적격 조사 "을"/"를": 마지막 글자를 읽었을 때 받침이 있으면 "을", 없으면 "를".
 * 한글은 받침으로, 숫자는 읽는 소리로("KR1" → 일 → 을), 영문은 알파벳 이름으로("JP" → 피 → 를) 판단한다.
 * 그 밖의 글자(기호 등)는 "를".
 */
export function objectParticle(text) {
  const last = [...text.trim()].pop() ?? ''
  const code = last.charCodeAt(0)
  if (code >= 0xac00 && code <= 0xd7a3) {
    return (code - 0xac00) % 28 === 0 ? '를' : '을'
  }
  if (/[0-9]/.test(last)) {
    return DIGIT_HAS_FINAL[last] ? '을' : '를'
  }
  if (/[a-z]/i.test(last)) {
    return LETTERS_WITH_FINAL.has(last.toUpperCase()) ? '을' : '를'
  }
  return '를'
}
