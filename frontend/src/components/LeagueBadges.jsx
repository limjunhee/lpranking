import { rankingModeLabel } from '../constants.js'

/**
 * 리그 설정 배지 (T4-4).
 * - 랭킹 방식은 항상 보인다: "주간 상승량 랭킹"(주황) / "티어 랭킹"(보라). 이름은 만들기 창 선택지와 같은 곳(constants.js)에서 가져온다
 * - 공개 여부는 공개일 때만 "공개"(초록). 비공개가 기본이라 배지 없이 둔다
 * - 공개이면서 승인 후 참가면 "승인 후 참가"(하늘) (T4-6): 리그 찾기에서 바로 들어갈 수 있는지 미리 알 수 있게
 * visibility를 넘기지 않는 곳(리그 찾기는 모두 공개)은 publicOnly로 공개 리그로 본다
 */
export default function LeagueBadges({ rankingMode, visibility, joinPolicy, publicOnly = false }) {
  const isPublic = publicOnly || visibility === 'PUBLIC'
  return (
    <>
      {rankingMode === 'TIER' && (
        <span className="shrink-0 rounded bg-purple-100 dark:bg-purple-400/15 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-purple-700 dark:text-purple-300">
          {rankingModeLabel('TIER')}
        </span>
      )}
      {rankingMode === 'WEEKLY_GAIN' && (
        <span className="shrink-0 rounded bg-orange-100 dark:bg-orange-400/15 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-orange-700 dark:text-orange-300">
          {rankingModeLabel('WEEKLY_GAIN')}
        </span>
      )}
      {isPublic && joinPolicy === 'APPROVAL' && (
        <span className="shrink-0 rounded bg-sky-100 dark:bg-sky-400/15 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-sky-700 dark:text-sky-300">승인 후 참가</span>
      )}
      {visibility === 'PUBLIC' && (
        <span className="shrink-0 rounded bg-green-100 dark:bg-green-400/15 px-2 py-0.5 text-xs font-medium whitespace-nowrap text-green-700 dark:text-green-300">공개</span>
      )}
    </>
  )
}
