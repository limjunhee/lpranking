import { formatDelta } from '../format.js'

/** 상승량 색: 상승 초록, 하락 빨강, 0과 배치 전은 회색 (명세 §9.4) */
function deltaClass(delta) {
  if (delta > 0) {
    return 'text-green-600 dark:text-green-400'
  }
  if (delta < 0) {
    return 'text-red-600 dark:text-red-400'
  }
  return 'text-subtle'
}

/**
 * 주간 랭킹 표 (명세 §9.4): 순위, Riot ID, 티어, 이번 주 상승량.
 * - 배치 전(UNRANKED)·수집 중(PENDING, 등록하고 아직 한 번도 수집 안 됨)은 순위·상승량이 "-"이고 서버가 맨 뒤에 보내 준다.
 *   티어 칸 글자("배치 전", "수집 중…")는 서버의 tierDisplay를 그대로 회색으로
 * - 리그장이면 줄마다 삭제 버튼 칸이 붙는다 (실제 권한은 백엔드가 확인)
 * - 좁은 화면: 칸 여백을 줄이고, 제목·삭제 버튼은 줄바꿈하지 않고, Riot ID는 띄어쓰기에서 먼저 줄바꿈한다.
 *   그래도 넘치면 표만 가로로 밀어서 본다(overflow-x-auto)
 * - 절대 점수(score)는 보여 주지 않는다. 사람이 보기엔 티어 글자가 쉽다
 * - Riot ID 아래에 등록한 회원의 닉네임을 작은 회색 글씨로 "추가: 닉네임" (T4-3)
 * - 줄을 누르면 onSelect(entry)로 이력 그래프 모달을 연다(T3-7). 키보드는 Riot ID 버튼(Tab → Enter).
 *   배치 전 줄도 열 수 있다(지난 기록이 있으면 보여 줌). 삭제 버튼을 누를 때는 열리지 않게 막는다
 * - 지난 기록(T4-13)에도 같은 표를 쓴다: deltaLabel("그 주"), emptyMessage를 바꾸고, onSelect를 안 주면 줄을 누를 수 없다
 *   (그 사이 리그에서 지워진 플레이어는 그래프를 볼 수 없으므로)
 */
export default function RankingTable({
  rankings,
  isOwner,
  onRemove,
  onSelect,
  deltaLabel = '이번 주',
  emptyMessage = '아직 등록된 플레이어가 없습니다. 아래에서 Riot ID를 등록해 보세요.',
}) {
  if (rankings.length === 0) {
    return (
      <p className="rounded-lg border border-dashed border-line-strong p-6 text-center text-sm text-muted">
        {emptyMessage}
      </p>
    )
  }

  return (
    <div className="overflow-x-auto rounded-lg border border-line bg-surface shadow-sm">
      <table className="w-full text-sm">
        <thead className="border-b border-line bg-surface-muted text-left text-xs whitespace-nowrap text-muted">
          <tr>
            <th scope="col" className="px-2 py-2 sm:px-3 text-center">순위</th>
            <th scope="col" className="px-2 py-2 sm:px-3">Riot ID</th>
            <th scope="col" className="px-2 py-2 sm:px-3">티어</th>
            <th scope="col" className="px-2 py-2 sm:px-3 text-right">{deltaLabel}</th>
            {isOwner && <th scope="col" className="px-2 py-2 sm:px-3"><span className="sr-only">삭제</span></th>}
          </tr>
        </thead>
        <tbody className="divide-y divide-line-soft">
          {rankings.map((entry) => (
            <tr
              key={entry.playerId}
              onClick={onSelect ? () => onSelect(entry) : undefined}
              className={onSelect ? 'cursor-pointer hover:bg-blue-50 dark:hover:bg-blue-400/10' : ''}
            >
              <td className="px-2 py-2 sm:px-3 text-center font-semibold">{entry.rank ?? '-'}</td>
              <td className="px-2 py-2 sm:px-3 break-words">
                {onSelect ? (
                  <button
                    type="button"
                    onClick={(event) => {
                      // 줄의 onClick과 두 번 열리지 않게
                      event.stopPropagation()
                      onSelect(entry)
                    }}
                    className="text-left hover:underline"
                  >
                    {entry.riotId}
                    {/* 화면 낭독기용: "Hide on bush#KR1 점수 그래프 보기"로 읽힌다 */}
                    <span className="sr-only"> 점수 그래프 보기</span>
                  </button>
                ) : (
                  <span>{entry.riotId}</span>
                )}
                {/* 이 플레이어를 이 리그에 등록한 회원 (T4-3). 칸을 늘리지 않으려고 Riot ID 아래 작은 글씨로 */}
                {entry.addedByNickname && (
                  // break-keep: 좁은 화면에서 닉네임이 글자 중간("리그장친/구")에서 끊기지 않게 단어 단위로만 줄바꿈
                  <div className="mt-0.5 text-xs break-keep text-subtle">추가: {entry.addedByNickname}</div>
                )}
              </td>
              <td className={`px-2 py-2 sm:px-3 whitespace-nowrap ${entry.status !== 'RANKED' ? 'text-subtle' : ''}`}>
                {entry.tierDisplay}
              </td>
              <td className={`px-2 py-2 sm:px-3 text-right font-semibold whitespace-nowrap ${deltaClass(entry.weeklyDelta)}`}>
                {formatDelta(entry.weeklyDelta)}
              </td>
              {isOwner && (
                <td className="px-2 py-2 sm:px-3 text-right">
                  <button
                    type="button"
                    onClick={(event) => {
                      // 삭제 버튼은 그래프 모달을 열지 않는다
                      event.stopPropagation()
                      onRemove(entry)
                    }}
                    className="rounded border border-line-strong px-2 py-0.5 text-xs whitespace-nowrap text-fg-soft hover:border-red-300 dark:hover:border-red-400/50 hover:text-red-600 dark:hover:text-red-400"
                  >
                    삭제
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
