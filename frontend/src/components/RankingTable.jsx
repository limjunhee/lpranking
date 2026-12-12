import { recordLinks, tierEmblemSrc } from '../constants.js'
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
 * 티어 칸: 엠블럼 + "에메랄드 3 60LP" (T4-16).
 * 좁은 화면(375px)에서는 엠블럼이 붙은 만큼 칸이 넓어져 Riot ID가 몇 글자씩 끊기고 표가 옆으로 넘쳤다.
 * 그래서 휴대폰에서는 엠블럼을 조금 줄이고 LP를 다음 줄로 내린다("에메랄드 3" / "60LP"). 넓은 화면은 한 줄.
 */
function TierCell({ entry }) {
  const src = entry.status === 'RANKED' ? tierEmblemSrc(entry.tier) : null
  if (!src) {
    return <span className="whitespace-nowrap">{entry.tierDisplay}</span>
  }
  // "에메랄드 3 60LP" → ["에메랄드 3", "60LP"]. LP로 끝나지 않으면 그대로 한 덩어리
  const match = /^(.*\S)\s+(\d+LP)$/.exec(entry.tierDisplay ?? '')
  return (
    <span className="inline-flex items-center gap-1 sm:gap-1.5">
      <img
        src={src}
        alt=""
        width="32"
        height="20"
        loading="lazy"
        decoding="async"
        className="h-4 w-6 shrink-0 object-contain sm:h-5 sm:w-8"
      />
      {match ? (
        <span>
          <span className="whitespace-nowrap">{match[1]}</span>{' '}
          <span className="whitespace-nowrap">{match[2]}</span>
        </span>
      ) : (
        <span className="whitespace-nowrap">{entry.tierDisplay}</span>
      )}
    </span>
  )
}

/** 맨 오른쪽 칸의 버튼(전적 검색·삭제) 공통 모양: 같은 높이·글자 크기, 흰 글자 */
const BUTTON_CLASS = 'rounded px-2 py-0.5 text-center text-[11px] leading-4 font-semibold whitespace-nowrap text-white'

/** 전적 사이트별 버튼 색 (사용자 결정): OP.GG 하늘색, LOL.PS 남색, 글자는 흰색 */
const RECORD_LINK_COLORS = {
  'OP.GG': 'bg-sky-500 hover:bg-sky-600',
  'LOL.PS': 'bg-blue-900 hover:bg-blue-950 dark:ring-1 dark:ring-white/20',
}

/**
 * 삭제 버튼 왼쪽의 전적 검색 버튼 [OP.GG] [LOL.PS] (T4-17).
 * - 로고는 상표라 쓰지 않고 글자 버튼으로. 색은 사이트별(RECORD_LINK_COLORS)
 *   (다크 모드에서 남색은 바탕과 비슷해서 옅은 테두리를 더한다)
 * - 새 탭으로 열고 rel="noopener noreferrer": 상대 사이트가 우리 창을 건드리지 못하고, 우리 사이트 주소(비공개)도 넘기지 않는다
 * - 줄을 누르면 그래프 창이 열리므로, 버튼을 누를 때는 그 동작을 막는다
 * - 화면 낭독기에는 "Hide on bush#KR1 OP.GG 전적 보기 (새 탭)"으로 읽힌다
 */
function RecordLinks({ riotId }) {
  const links = recordLinks(riotId)
  if (links.length === 0) {
    return null
  }
  return (
    <>
      {links.map((link) => (
        <a
          key={link.label}
          href={link.href}
          target="_blank"
          rel="noopener noreferrer"
          onClick={(event) => event.stopPropagation()}
          aria-label={`${riotId} ${link.label} 전적 보기 (새 탭)`}
          className={`${BUTTON_CLASS} ${RECORD_LINK_COLORS[link.label]}`}
        >
          {link.label}
        </a>
      ))}
    </>
  )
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
 * - 티어 글자 앞에 Riot 공식 티어 엠블럼(T4-16). 랭크가 있을 때(RANKED)만, 배치 전·수집 중은 글자만.
 *   엠블럼마다 가로 폭이 달라서 같은 크기 상자(넓은 화면 32×20, 휴대폰 24×16) 안에 맞춰 넣어 글자 시작 위치를 맞춘다.
 *   그림은 장식이라 화면 낭독기에는 숨기고(alt=""), 티어는 옆 글자로 읽힌다
 * - showRecordLinks면 맨 오른쪽 칸에 전적 검색 버튼(T4-17), 리그장이면 그 오른쪽에 삭제 버튼: [OP.GG] [LOL.PS] [삭제].
 *   이번 주 표만 켠다: 지난 기록은 "그때 이름"이라 그 뒤 닉네임을 바꾼 유저는 전적 사이트에서 찾을 수 없기 때문.
 *   좁은 화면에서는 칸 폭을 줄이려고 버튼을 세로로 쌓는다(넓은 화면은 한 줄)
 */
export default function RankingTable({
  rankings,
  isOwner,
  onRemove,
  onSelect,
  showRecordLinks = false,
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
            {(showRecordLinks || isOwner) && (
              <th scope="col" className="px-2 py-2 sm:px-3">
                <span className="sr-only">{[showRecordLinks && '전적 검색', isOwner && '삭제'].filter(Boolean).join('·')}</span>
              </th>
            )}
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
              <td className={`px-2 py-2 sm:px-3 sm:whitespace-nowrap ${entry.status !== 'RANKED' ? 'text-subtle' : ''}`}>
                <TierCell entry={entry} />
              </td>
              <td className={`px-2 py-2 sm:px-3 text-right font-semibold whitespace-nowrap ${deltaClass(entry.weeklyDelta)}`}>
                {formatDelta(entry.weeklyDelta)}
              </td>
              {(showRecordLinks || isOwner) && (
                <td className="px-2 py-2 sm:px-3">
                  <div className="flex flex-col items-stretch gap-1 sm:flex-row sm:items-center sm:justify-end">
                    {showRecordLinks && <RecordLinks riotId={entry.riotId} />}
                    {isOwner && (
                      <button
                        type="button"
                        onClick={(event) => {
                          // 삭제 버튼은 그래프 모달을 열지 않는다
                          event.stopPropagation()
                          onRemove(entry)
                        }}
                        className={`${BUTTON_CLASS} bg-red-600 hover:bg-red-700`}
                      >
                        삭제
                      </button>
                    )}
                  </div>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
