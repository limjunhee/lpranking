/**
 * 리그 설정 배지 (T4-4). 기본값(주간 상승량, 비공개)은 배지 없이 두고, 다를 때만 "티어 랭킹"·"공개"를 붙인다.
 * 화면을 깔끔하게 두면서 다른 리그와 다른 점만 눈에 띄게 하려는 것이다.
 */
export default function LeagueBadges({ rankingMode, visibility }) {
  return (
    <>
      {rankingMode === 'TIER' && (
        <span className="shrink-0 rounded bg-purple-100 px-2 py-0.5 text-xs font-medium text-purple-700">티어 랭킹</span>
      )}
      {visibility === 'PUBLIC' && (
        <span className="shrink-0 rounded bg-green-100 px-2 py-0.5 text-xs font-medium text-green-700">공개</span>
      )}
    </>
  )
}
