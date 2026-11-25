import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'

import { getErrorMessage } from '../api/client.js'
import { deleteLeague, fetchLeague, removePlayer, updateLeagueSettings } from '../api/league.js'
import { fetchRanking } from '../api/ranking.js'
import AddPlayerForm from '../components/AddPlayerForm.jsx'
import ErrorAlert from '../components/ErrorAlert.jsx'
import InviteCodeBox from '../components/InviteCodeBox.jsx'
import LeagueBadges from '../components/LeagueBadges.jsx'
import LeagueSettingsModal from '../components/LeagueSettingsModal.jsx'
import PlayerHistoryModal from '../components/PlayerHistoryModal.jsx'
import RankingTable from '../components/RankingTable.jsx'
import SuccessAlert from '../components/SuccessAlert.jsx'
import { MAX_PLAYERS_PER_LEAGUE } from '../constants.js'
import { formatDateTime, formatWeekStart, objectParticle } from '../format.js'

/**
 * 리그 상세 (명세 §9.3 /leagues/:leagueId, §9.4).
 * - 위: 리그 이름, 멤버·플레이어 수, 초대 코드(복사), 마지막 갱신 시각
 * - 가운데: 랭킹 표. 리그의 랭킹 방식(T4-4)에 따라 "주간 랭킹"(상승량순) 또는 "티어 랭킹"(현재 점수순)
 * - 아래: Riot ID 등록 폼, (리그장만) 리그 삭제
 * - (리그장만) 제목 옆 "리그 설정": 이름·랭킹 방식·공개 여부를 바꾸는 창 (T4-4)
 * - 결과 안내는 위쪽 한 자리 (성공 초록, 오류 빨강) — T3-5와 같은 방식
 * - 멤버가 아니면(403) 또는 없는 리그면(404) 그 메시지와 "내 리그로" 링크만 보여 준다.
 *   화면 이동(RequireAuth)은 로그인만 보고, 실제 권한은 백엔드가 판단한다 (명세 §9.2)
 * - 랭킹 표의 줄을 누르면 그 플레이어의 점수 이력 그래프 모달(T3-7)
 * - 자동 새로고침은 하지 않는다. 화면을 열 때와 등록·삭제 직후에만 불러온다 (수집이 10분마다라 이득이 작음)
 */
export default function LeagueDetailPage() {
  const { leagueId } = useParams()
  const navigate = useNavigate()

  const [league, setLeague] = useState(null)
  const [ranking, setRanking] = useState(null)
  // 'loading' | 'ready' | 'error'
  const [loadStatus, setLoadStatus] = useState('loading')
  const [loadError, setLoadError] = useState({ message: '', retryable: false })
  // 위쪽 안내 한 자리: { type: 'success' | 'error', content }
  const [message, setMessage] = useState(null)
  const [removingPlayerId, setRemovingPlayerId] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const [settingsOpen, setSettingsOpen] = useState(false)
  // 이력 그래프를 보고 있는 플레이어 (랭킹 표의 한 줄). null이면 모달 닫힘
  const [selectedPlayer, setSelectedPlayer] = useState(null)
  // 모달이 Esc 처리를 매번 다시 걸지 않도록 같은 함수를 유지한다
  const closeHistory = useCallback(() => setSelectedPlayer(null), [])

  // 리그 상세와 랭킹을 동시에 불러온다
  const load = useCallback(async () => {
    try {
      const [leagueData, rankingData] = await Promise.all([fetchLeague(leagueId), fetchRanking(leagueId)])
      setLeague(leagueData)
      setRanking(rankingData)
      setLoadStatus('ready')
    } catch (error) {
      const status = error?.response?.status
      // 403(멤버 아님)·404(없는 리그)는 다시 시도해도 같으므로 "다시 시도" 버튼을 보여 주지 않는다
      setLoadError({ message: getErrorMessage(error), retryable: status !== 403 && status !== 404 })
      setLoadStatus('error')
    }
  }, [leagueId])

  // 다른 리그로 옮겨 가면 처음부터 다시 불러온다
  useEffect(() => {
    setLoadStatus('loading')
    setMessage(null)
    load()
  }, [load])

  const showSuccess = (content) => setMessage({ type: 'success', content })
  const showError = (content) => setMessage({ type: 'error', content })
  const clearMessage = () => setMessage(null)

  const handleRegistered = (registered) => {
    // "Hide on bush#KR1을 등록했습니다. ..." (사용자 요청 문구, 을/를은 끝 글자에 맞춰 자동)
    showSuccess(
      <>
        <strong className="break-all">{registered.riotId}</strong>
        {objectParticle(registered.riotId)} 등록했습니다. 랭크가 보이지 않을 경우 잠시 후에 표시됩니다. (최대 10분)
      </>,
    )
    load()
  }

  const handleRemove = async (entry) => {
    if (!window.confirm(`이 리그에서 플레이어를 삭제할까요?\n${entry.riotId}\n(랭크 기록은 지워지지 않고, 다시 등록할 수 있습니다)`)) {
      return
    }
    clearMessage()
    setRemovingPlayerId(entry.playerId)
    try {
      await removePlayer(leagueId, entry.playerId)
      showSuccess(<>삭제했습니다: <strong className="break-all">{entry.riotId}</strong></>)
      await load()
    } catch (error) {
      showError(`삭제하지 못했습니다: ${getErrorMessage(error)}`)
    } finally {
      setRemovingPlayerId(null)
    }
  }

  // 설정 저장: 랭킹 방식이 바뀌면 순위표 정렬도 바뀌므로 상세와 랭킹을 다시 불러온다
  const handleSaveSettings = async (settings) => {
    await updateLeagueSettings(leagueId, settings)
    setSettingsOpen(false)
    showSuccess('리그 설정을 저장했습니다.')
    await load()
  }

  const handleDeleteLeague = async () => {
    if (!window.confirm(`리그를 삭제할까요?\n${league.name}\n플레이어 등록과 참가 기록이 모두 지워지고 되돌릴 수 없습니다.`)) {
      return
    }
    clearMessage()
    setDeleting(true)
    try {
      await deleteLeague(leagueId)
      // 내 리그 목록으로 가서 거기 위쪽 안내에 결과를 보여 준다
      navigate('/', { state: { flash: `리그를 삭제했습니다: ${league.name}` } })
    } catch (error) {
      showError(`리그를 삭제하지 못했습니다: ${getErrorMessage(error)}`)
      setDeleting(false)
    }
  }

  const backLink = (
    <Link to="/" className="text-sm text-blue-600 hover:underline">
      ← 내 리그
    </Link>
  )

  if (loadStatus === 'loading') {
    return (
      <section>
        {backLink}
        <p className="mt-4 text-sm text-gray-500">불러오는 중…</p>
      </section>
    )
  }

  if (loadStatus === 'error') {
    return (
      <section>
        {backLink}
        <div className="mt-4">
          <ErrorAlert message={loadError.message} />
          {loadError.retryable ? (
            <button
              type="button"
              onClick={() => {
                setLoadStatus('loading')
                load()
              }}
              className="rounded border border-gray-300 px-3 py-1 text-sm hover:bg-gray-100"
            >
              다시 시도
            </button>
          ) : (
            <Link to="/" className="text-sm text-blue-600 hover:underline">
              내 리그로 돌아가기
            </Link>
          )}
        </div>
      </section>
    )
  }

  const updatedAt = formatDateTime(ranking.updatedAt)

  return (
    <section>
      {backLink}

      <header className="mt-2 mb-4">
        <div className="flex flex-wrap items-center gap-2">
          <h1 className="text-xl font-bold break-all">{league.name}</h1>
          {league.isOwner && (
            <span className="rounded bg-blue-100 px-2 py-0.5 text-xs font-medium text-blue-700">리그장</span>
          )}
          <LeagueBadges rankingMode={league.rankingMode} visibility={league.visibility} />
          {league.isOwner && (
            <button
              type="button"
              onClick={() => {
                clearMessage()
                setSettingsOpen(true)
              }}
              className="ml-auto rounded border border-gray-300 px-3 py-1 text-sm whitespace-nowrap text-gray-700 hover:bg-gray-100"
            >
              리그 설정
            </button>
          )}
        </div>
        <p className="mt-1 text-sm text-gray-500">
          멤버 {league.memberCount}명 · 플레이어 {league.players.length}/{MAX_PLAYERS_PER_LEAGUE}명
        </p>
        <div className="mt-3 flex flex-wrap items-center gap-x-6 gap-y-2">
          <InviteCodeBox
            code={league.inviteCode}
            onCopyFailed={() => showError('복사하지 못했습니다. 코드를 직접 선택해 복사해 주세요.')}
          />
          <span className="text-sm text-gray-500">
            마지막 갱신: {updatedAt ?? '아직 수집 전'}
          </span>
        </div>
      </header>

      {message?.type === 'success' && <SuccessAlert>{message.content}</SuccessAlert>}
      {message?.type === 'error' && <ErrorAlert message={message.content} />}

      <div className="mb-2 flex items-baseline justify-between">
        <h2 className="font-semibold">{ranking.rankingMode === 'TIER' ? '티어 랭킹' : '주간 랭킹'}</h2>
        <span className="text-xs text-gray-500">이번 주: {formatWeekStart(ranking.weekStart)}부터</span>
      </div>
      <div className="mb-8">
        <RankingTable
          rankings={ranking.rankings}
          isOwner={league.isOwner}
          removingPlayerId={removingPlayerId}
          onRemove={handleRemove}
          onSelect={setSelectedPlayer}
        />
      </div>

      <div className="mb-8 max-w-md">
        <AddPlayerForm
          leagueId={leagueId}
          onRegistered={handleRegistered}
          onError={showError}
          onSubmitStart={clearMessage}
        />
      </div>

      {settingsOpen && (
        <LeagueSettingsModal
          title="리그 설정"
          submitLabel="저장"
          submittingLabel="저장 중…"
          initial={{ name: league.name, rankingMode: league.rankingMode, visibility: league.visibility }}
          onSubmit={handleSaveSettings}
          onClose={() => setSettingsOpen(false)}
        />
      )}

      {selectedPlayer && (
        <PlayerHistoryModal leagueId={leagueId} player={selectedPlayer} onClose={closeHistory} />
      )}

      {league.isOwner && (
        <div className="rounded-lg border border-red-200 bg-white p-4">
          <h2 className="mb-1 font-semibold text-red-700">리그 삭제</h2>
          <p className="mb-3 text-xs text-gray-500">
            리그장만 할 수 있습니다. 플레이어 등록과 참가 기록이 모두 지워지고 되돌릴 수 없습니다.
          </p>
          <button
            type="button"
            onClick={handleDeleteLeague}
            disabled={deleting}
            className="rounded border border-red-300 px-3 py-1.5 text-sm text-red-700 hover:bg-red-50 disabled:opacity-50"
          >
            {deleting ? '삭제 중…' : '리그 삭제'}
          </button>
        </div>
      )}
    </section>
  )
}
