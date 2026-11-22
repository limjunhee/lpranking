import { useCallback, useEffect, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { fetchMyLeagues } from '../api/league.js'
import CreateLeagueForm from '../components/CreateLeagueForm.jsx'
import ErrorAlert from '../components/ErrorAlert.jsx'
import JoinLeagueForm from '../components/JoinLeagueForm.jsx'
import LeagueCard from '../components/LeagueCard.jsx'
import SuccessAlert from '../components/SuccessAlert.jsx'

/**
 * 내 리그 목록 (명세 §9.3 /, §9.4). 로그인하면 처음 보는 화면.
 * - 위: 리그 만들기 폼, 초대 코드 참가 폼 (넓은 화면은 나란히, 좁은 화면은 위아래)
 * - 아래: 내가 참가한 리그 카드 (서버 순서 = 참가한 순서). 카드를 누르면 리그 상세
 * - 만들기·참가에 성공하면 이 화면에 머물면서 목록을 다시 불러오고 안내를 띄운다 (사용자 결정).
 *   만들었을 때는 친구에게 보낼 초대 코드를 안내에 함께 보여 준다.
 */
export default function LeagueListPage() {
  const [leagues, setLeagues] = useState([])
  // 'loading': 처음 불러오는 중, 'ready': 불러옴, 'error': 실패
  const [loadStatus, setLoadStatus] = useState('loading')
  const [loadError, setLoadError] = useState('')
  const [notice, setNotice] = useState(null)

  const loadLeagues = useCallback(async () => {
    try {
      setLeagues(await fetchMyLeagues())
      setLoadStatus('ready')
    } catch (error) {
      setLoadError(getErrorMessage(error))
      setLoadStatus('error')
    }
  }, [])

  useEffect(() => {
    loadLeagues()
  }, [loadLeagues])

  const retry = () => {
    setLoadStatus('loading')
    loadLeagues()
  }

  const handleCreated = (created) => {
    setNotice(
      <>
        새 리그를 만들었습니다: <strong className="break-all">{created.name}</strong>. 친구에게 보낼 초대 코드:{' '}
        <span className="font-mono font-semibold">{created.inviteCode}</span>
      </>,
    )
    loadLeagues()
  }

  const handleJoined = (joined) => {
    setNotice(<>리그에 참가했습니다: <strong className="break-all">{joined.name}</strong></>)
    loadLeagues()
  }

  // 새로 제출을 시작하면 지난 안내는 지운다
  const clearNotice = () => setNotice(null)

  const ownedCount = leagues.filter((league) => league.isOwner).length

  return (
    <section>
      <h1 className="mb-4 text-xl font-bold">내 리그</h1>

      <SuccessAlert>{notice}</SuccessAlert>

      <div className="mb-8 grid gap-4 md:grid-cols-2">
        <CreateLeagueForm ownedCount={ownedCount} onCreated={handleCreated} onSubmitStart={clearNotice} />
        <JoinLeagueForm onJoined={handleJoined} onSubmitStart={clearNotice} />
      </div>

      <h2 className="mb-3 font-semibold">참가한 리그</h2>
      {loadStatus === 'loading' && <p className="text-sm text-gray-500">불러오는 중…</p>}

      {loadStatus === 'error' && (
        <div>
          <ErrorAlert message={loadError} />
          <button
            type="button"
            onClick={retry}
            className="rounded border border-gray-300 px-3 py-1 text-sm hover:bg-gray-100"
          >
            다시 시도
          </button>
        </div>
      )}

      {loadStatus === 'ready' && leagues.length === 0 && (
        <p className="rounded-lg border border-dashed border-gray-300 p-6 text-center text-sm text-gray-500">
          아직 참가한 리그가 없습니다. 리그를 만들거나 초대 코드로 참가해 보세요.
        </p>
      )}

      {loadStatus === 'ready' && leagues.length > 0 && (
        <ul className="grid gap-3 sm:grid-cols-2">
          {leagues.map((league) => (
            <li key={league.id}>
              <LeagueCard league={league} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
