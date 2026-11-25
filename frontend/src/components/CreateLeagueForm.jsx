import { useState } from 'react'

import { createLeague } from '../api/league.js'
import { MAX_OWNED_LEAGUES } from '../constants.js'
import LeagueSettingsModal from './LeagueSettingsModal.jsx'

/**
 * 리그 만들기 카드 (명세 §9.4, §8.2 POST /api/leagues).
 * - T4-4부터 카드에서 바로 이름을 받지 않고, "만들기"를 누르면 리그 설정 창(이름·랭킹 방식·공개 여부)이 열린다
 * - 만든 개수 안내만 하고 버튼은 막지 않는다. 5개를 넘으면 서버의 LEAGUE_LIMIT_EXCEEDED 메시지를 창 안에 보여 준다
 * - 성공하면 창을 닫고 onCreated(응답)를 부른다. 목록 화면에 머물고 위쪽 안내 자리에 결과를 보여 준다 (사용자 결정)
 */
export default function CreateLeagueForm({ ownedCount, onCreated, onSubmitStart }) {
  const [open, setOpen] = useState(false)

  const handleSubmit = async (settings) => {
    const created = await createLeague(settings)
    setOpen(false)
    onCreated(created)
  }

  return (
    <div className="rounded-lg border border-gray-200 bg-white p-4 shadow-sm">
      <h2 className="mb-1 font-semibold">리그 만들기</h2>
      <p className="mb-3 text-xs text-gray-500">
        리그는 최대 {MAX_OWNED_LEAGUES}개까지 만들 수 있습니다 (지금 {ownedCount}개)
      </p>
      <button
        type="button"
        onClick={() => {
          onSubmitStart?.()
          setOpen(true)
        }}
        className="w-full rounded bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
      >
        만들기
      </button>

      {open && (
        <LeagueSettingsModal
          title="새 리그 만들기"
          submitLabel="만들기"
          submittingLabel="만드는 중…"
          onSubmit={handleSubmit}
          onClose={() => setOpen(false)}
        />
      )}
    </div>
  )
}
