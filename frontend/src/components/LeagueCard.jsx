import { Link } from 'react-router'

import { MAX_PLAYERS_PER_LEAGUE } from '../constants.js'
import LeagueBadges from './LeagueBadges.jsx'

/**
 * 내 리그 목록의 카드 하나 (명세 §9.4). 카드 전체가 리그 상세로 가는 링크다.
 * 리그 이름, (내가 리그장이면) 리그장 배지, (기본값과 다르면) 티어 랭킹·공개 배지(T4-4), 멤버 수, 플레이어 수/20
 */
export default function LeagueCard({ league }) {
  return (
    <Link
      to={`/leagues/${league.id}`}
      className="block rounded-lg border border-gray-200 bg-white p-4 shadow-sm transition hover:border-blue-300 hover:shadow"
    >
      <div className="mb-2 flex items-start justify-between gap-2">
        <h3 className="font-semibold break-all">{league.name}</h3>
        <div className="flex shrink-0 flex-wrap justify-end gap-1">
          <LeagueBadges rankingMode={league.rankingMode} visibility={league.visibility} />
          {league.isOwner && (
            <span className="shrink-0 rounded bg-blue-100 px-2 py-0.5 text-xs font-medium text-blue-700">리그장</span>
          )}
        </div>
      </div>
      <p className="text-sm text-gray-500">
        멤버 {league.memberCount}명 · 플레이어 {league.playerCount}/{MAX_PLAYERS_PER_LEAGUE}명
      </p>
    </Link>
  )
}
