import { Link } from 'react-router'

import { MAX_PLAYERS_PER_LEAGUE } from '../constants.js'
import LeagueBadges from './LeagueBadges.jsx'

/**
 * 내 리그 목록의 카드 하나 (명세 §9.4). 카드 전체가 리그 상세로 가는 링크다.
 * 리그 이름, 배지 줄(랭킹 방식·공개 여부(T4-4), 내가 리그장이면 리그장), 멤버 수, 플레이어 수/20
 * - 내가 리그장이고 대기 중인 참가 신청이 있으면 빨간 "참가 신청 N" (T4-6): 리그마다 들어가 보지 않아도 알 수 있게
 * - 배지는 이름 아래 한 줄로: 배지가 길어("주간 상승량 랭킹") 이름 옆에 두면 휴대폰에서 이름이 좁아져 여러 줄로 끊긴다
 * - 이름은 단어 중간에서 끊지 않는다(break-keep). 띄어쓰기 없이 아주 긴 이름만 넘칠 때 끊는다(break-words)
 */
export default function LeagueCard({ league }) {
  return (
    <Link
      to={`/leagues/${league.id}`}
      className="block rounded-lg border border-line bg-surface p-4 shadow-sm transition hover:border-blue-300 dark:hover:border-blue-400/50 hover:shadow"
    >
      <h3 className="mb-1 font-semibold break-words break-keep">{league.name}</h3>
      <div className="mb-2 flex flex-wrap gap-1">
        {league.isOwner && league.pendingRequestCount > 0 && (
          <span className="shrink-0 rounded bg-red-100 dark:bg-red-400/15 px-2 py-0.5 text-xs font-medium text-red-700 dark:text-red-300">
            참가 신청 {league.pendingRequestCount}
          </span>
        )}
        {league.isOwner && (
          <span className="shrink-0 rounded bg-blue-100 dark:bg-blue-400/15 px-2 py-0.5 text-xs font-medium text-blue-700 dark:text-blue-300">리그장</span>
        )}
        <LeagueBadges rankingMode={league.rankingMode} visibility={league.visibility} joinPolicy={league.joinPolicy} />
      </div>
      <p className="text-sm text-muted">
        멤버 {league.memberCount}명 · 플레이어 {league.playerCount}/{MAX_PLAYERS_PER_LEAGUE}명
      </p>
    </Link>
  )
}
