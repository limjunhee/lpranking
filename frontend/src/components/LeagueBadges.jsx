/**
 * 리그 설정 배지 (T4-4).
 * - 랭킹 방식은 항상 보인다: "주간 랭킹"(주황) / "티어 랭킹"(보라) (사용자 요청으로 주간도 배지를 붙임)
 * - 공개 여부는 공개일 때만 "공개"(초록). 비공개가 기본이라 배지 없이 둔다
 */
export default function LeagueBadges({ rankingMode, visibility }) {
  return (
    <>
      {rankingMode === 'TIER' && (
        <span className="shrink-0 rounded bg-purple-100 px-2 py-0.5 text-xs font-medium text-purple-700">티어 랭킹</span>
      )}
      {rankingMode === 'WEEKLY_GAIN' && (
        <span className="shrink-0 rounded bg-orange-100 px-2 py-0.5 text-xs font-medium text-orange-700">주간 랭킹</span>
      )}
      {visibility === 'PUBLIC' && (
        <span className="shrink-0 rounded bg-green-100 px-2 py-0.5 text-xs font-medium text-green-700">공개</span>
      )}
    </>
  )
}
