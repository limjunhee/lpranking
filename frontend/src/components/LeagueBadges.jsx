import { rankingModeLabel } from '../constants.js'

/**
 * 리그 설정 배지 (T4-4).
 * - 랭킹 방식은 항상 보인다: "주간 상승량 랭킹"(주황) / "티어 랭킹"(보라). 이름은 만들기 창 선택지와 같은 곳(constants.js)에서 가져온다
 * - 공개 여부는 공개일 때만 "공개"(초록). 비공개가 기본이라 배지 없이 둔다
 */
export default function LeagueBadges({ rankingMode, visibility }) {
  return (
    <>
      {rankingMode === 'TIER' && (
        <span className="shrink-0 rounded bg-purple-100 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-purple-700">
          {rankingModeLabel('TIER')}
        </span>
      )}
      {rankingMode === 'WEEKLY_GAIN' && (
        <span className="shrink-0 rounded bg-orange-100 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-orange-700">
          {rankingModeLabel('WEEKLY_GAIN')}
        </span>
      )}
      {visibility === 'PUBLIC' && (
        <span className="shrink-0 rounded bg-green-100 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-green-700">공개</span>
      )}
    </>
  )
}
