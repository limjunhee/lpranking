import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'

import { getErrorMessage } from '../api/client.js'
import {
  deleteLeague,
  cancelJoinRequest,
  fetchLeague,
  joinPublicLeague,
  leaveLeague,
  regenerateInviteCode,
  removePlayer,
  requestJoin,
  updateLeagueSettings,
} from '../api/league.js'
import { fetchRanking } from '../api/ranking.js'
import AddPlayerForm from '../components/AddPlayerForm.jsx'
import ConfirmModal from '../components/ConfirmModal.jsx'
import ErrorAlert from '../components/ErrorAlert.jsx'
import HallOfFameView from '../components/HallOfFameView.jsx'
import InviteCodeBox from '../components/InviteCodeBox.jsx'
import LeagueBadges from '../components/LeagueBadges.jsx'
import LeagueSettingsModal from '../components/LeagueSettingsModal.jsx'
import MemberCard from '../components/MemberCard.jsx'
import PlayerHistoryModal from '../components/PlayerHistoryModal.jsx'
import RankingTable from '../components/RankingTable.jsx'
import SuccessAlert from '../components/SuccessAlert.jsx'
import WeeklyResultView from '../components/WeeklyResultView.jsx'
import { MAX_PLAYERS_PER_LEAGUE, rankingModeLabel } from '../constants.js'
import { formatDateTime, formatWeekStart, objectParticle } from '../format.js'

/**
 * 리그 상세 (명세 §9.3 /leagues/:leagueId, §9.4).
 * - 위: 리그 이름, 멤버·플레이어 수, 초대 코드(복사), 마지막 갱신 시각
 * - 가운데: 랭킹 표. 표 제목은 리그의 랭킹 방식(T4-4) 이름 "주간 상승량 랭킹"(상승량순) 또는 "티어 랭킹"(현재 점수순)
 * - 아래: Riot ID 등록 폼
 * - (리그장만) 초대 코드 옆 "새로 만들기"(T4-12, 흰 버튼 확인 창 [아니오] [예]). 제목 옆 "리그 설정"(T4-4)과 "리그 삭제". 삭제는 브라우저 확인 창 대신 경고 창(ConfirmModal)으로 묻는다 (사용자 요청)
 * - 공개 리그를 멤버가 아닌 사람이 보면(T4-5): "둘러보는 중" 안내와 "참가하기". 초대 코드·Riot ID 등록은 숨긴다(읽기 전용)
 * - 승인 후 참가 공개 리그(T4-6)를 둘러보면 "참가 신청" / 신청해 두었으면 "신청 취소"
 * - 멤버에게는 Riot ID 등록 카드 옆(좁은 화면은 아래)에 멤버 카드(멤버 목록, 리그장에게는 참가 신청 승인·거절(T4-6)·멤버 내보내기(T4-7)·리그장 넘기기(T4-9))
 * - 리그장의 플레이어 삭제도 같은 경고 창으로 묻는다(T4-7). 리그 안에서 지우는 일은 모두 같은 모양
 * - 리그장이 아닌 멤버는 제목 줄 오른쪽에 빨간 "리그 나가기"(T4-5) → 경고 창. 리그장은 나갈 수 없고 리그 삭제만 (사용자 요청: 스크롤 없이 보이게)
 * - 결과 안내는 위쪽 한 자리 (성공 초록, 오류 빨강) — T3-5와 같은 방식
 * - 멤버가 아니면(403) 또는 없는 리그면(404) 그 메시지와 "내 리그로" 링크만 보여 준다.
 *   화면 이동(RequireAuth)은 로그인만 보고, 실제 권한은 백엔드가 판단한다 (명세 §9.2)
 * - 랭킹 표의 줄을 누르면 그 플레이어의 점수 이력 그래프 모달(T3-7)
 * - 순위표 위 [이번 주] [지난 기록] [명예의 전당] 탭(T4-13·T4-14). 지난 기록은 확정된 주 결과를 ◀ ▶로 넘겨 보고(WeeklyResultView),
 *   명예의 전당은 주간 상승량 1위 기록(HallOfFameView)
 * - 자동 새로고침은 하지 않는다. 화면을 열 때와 등록·삭제 직후에만 불러온다 (수집이 5분마다라 이득이 작음)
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
  // 삭제 경고 창에 띄운 플레이어 (랭킹 표의 한 줄, T4-7에서 브라우저 확인 창 대신). null이면 창 닫힘
  const [removeTarget, setRemoveTarget] = useState(null)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [settingsOpen, setSettingsOpen] = useState(false)
  const [joining, setJoining] = useState(false)
  const [leaveOpen, setLeaveOpen] = useState(false)
  // 초대 코드 새로 만들기 확인 창 (T4-12, 리그장만)
  const [regenerateOpen, setRegenerateOpen] = useState(false)
  // 이력 그래프를 보고 있는 플레이어 (랭킹 표의 한 줄). null이면 모달 닫힘
  const [selectedPlayer, setSelectedPlayer] = useState(null)
  // 순위표 탭 (T4-13·T4-14): 'current' 이번 주 | 'past' 지난 기록 | 'fame' 명예의 전당
  const [rankingView, setRankingView] = useState('current')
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
        {objectParticle(registered.riotId)} 등록했습니다. 랭크가 보이지 않을 경우 잠시 후에 표시됩니다. (최대 5분)
      </>,
    )
    load()
  }

  // 플레이어 삭제 (리그장): 경고 창에서 "삭제"를 누르면 부른다. 실패하면 경고 창 안에 오류가 나온다(ConfirmModal)
  const handleRemove = async () => {
    const entry = removeTarget
    await removePlayer(leagueId, entry.playerId)
    setRemoveTarget(null)
    showSuccess(<>삭제했습니다: <strong className="break-all">{entry.riotId}</strong></>)
    await load()
  }

  // 멤버 내보내기 (T4-7, 멤버 카드에서): 결과를 위쪽 안내에 보여 주고 상세(멤버 수)를 다시 불러온다
  const handleKicked = (nickname, banned) => {
    showSuccess(<><strong className="break-all">{nickname}</strong>님을 {banned ? '내보내고 차단했습니다.' : '내보냈습니다.'}</>)
    load()
  }

  // 차단 해제 (T4-11, 멤버 카드에서): 결과만 위쪽 안내에 (멤버 수는 그대로)
  const handleUnbanned = (nickname) => {
    showSuccess(<><strong className="break-all">{nickname}</strong>님의 차단을 해제했습니다.</>)
  }

  // 리그장 넘기기 (T4-9, 멤버 카드에서): 다시 불러오면 isOwner가 false가 되어 리그장 버튼이 사라지고 "리그 나가기"가 보인다
  const handleTransferred = (nickname) => {
    showSuccess(<><strong className="break-all">{nickname}</strong>님에게 리그장을 넘겼습니다.</>)
    load()
  }

  // 설정 저장: 랭킹 방식이 바뀌면 순위표 정렬도 바뀌므로 상세와 랭킹을 다시 불러온다
  const handleSaveSettings = async (settings) => {
    await updateLeagueSettings(leagueId, settings)
    setSettingsOpen(false)
    showSuccess('리그 설정을 저장했습니다.')
    await load()
  }

  // 공개 리그 바로 참가 (T4-5): 참가하면 멤버 화면(초대 코드·등록 폼)으로 다시 불러온다
  const handleJoin = async () => {
    clearMessage()
    setJoining(true)
    try {
      await joinPublicLeague(leagueId)
      showSuccess('리그에 참가했습니다. 이제 Riot ID를 등록하고 함께 겨룰 수 있습니다.')
      await load()
    } catch (error) {
      showError(`참가하지 못했습니다: ${getErrorMessage(error)}`)
    } finally {
      setJoining(false)
    }
  }

  // 참가 신청·취소 (T4-6, 승인 후 참가 리그를 둘러볼 때): 결과를 위쪽 안내에 보여 주고 상세를 다시 불러온다
  const handleRequest = async () => {
    clearMessage()
    setJoining(true)
    try {
      await requestJoin(leagueId)
      showSuccess('참가 신청을 보냈습니다. 리그장이 승인하면 내 리그 목록에 나타납니다.')
      await load()
    } catch (error) {
      showError(`참가 신청하지 못했습니다: ${getErrorMessage(error)}`)
    } finally {
      setJoining(false)
    }
  }

  const handleCancelRequest = async () => {
    clearMessage()
    setJoining(true)
    try {
      await cancelJoinRequest(leagueId)
      showSuccess('참가 신청을 취소했습니다.')
      await load()
    } catch (error) {
      showError(`신청을 취소하지 못했습니다: ${getErrorMessage(error)}`)
    } finally {
      setJoining(false)
    }
  }

  // 리그 나가기 (T4-5, 리그장이 아닌 멤버): 경고 창에서 "나가기"를 누르면 부른다. 실패하면 경고 창 안에 오류
  const handleLeave = async () => {
    await leaveLeague(leagueId)
    // 내 리그 목록으로 가서 거기 위쪽 안내에 결과를 보여 준다
    navigate('/', { state: { flash: `리그에서 나왔습니다: ${league.name}` } })
  }

  // 초대 코드 새로 만들기 (T4-12): 확인 창에서 "예"를 누르면 부른다. 실패하면 창 안에 오류가 나온다(ConfirmModal)
  const handleRegenerate = async () => {
    await regenerateInviteCode(leagueId)
    setRegenerateOpen(false)
    showSuccess('초대 코드를 새로 만들었습니다.')
    await load()
  }

  // 리그 삭제: 경고 창에서 "삭제"를 누르면 부른다. 실패하면 경고 창 안에 오류가 나온다(ConfirmModal)
  const handleDeleteLeague = async () => {
    await deleteLeague(leagueId)
    // 내 리그 목록으로 가서 거기 위쪽 안내에 결과를 보여 준다
    navigate('/', { state: { flash: `리그를 삭제했습니다: ${league.name}` } })
  }

  // 둘러보는 중(멤버 아님)이면 리그 찾기로, 아니면 내 리그로 돌아간다
  const browsing = league && !league.isMember
  const backLink = browsing ? (
    <Link to="/leagues/find" className="text-sm text-blue-600 dark:text-blue-400 hover:underline">
      ← 리그 찾기
    </Link>
  ) : (
    <Link to="/" className="text-sm text-blue-600 dark:text-blue-400 hover:underline">
      ← 내 리그
    </Link>
  )

  if (loadStatus === 'loading') {
    return (
      <section>
        {backLink}
        <p className="mt-4 text-sm text-muted">불러오는 중…</p>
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
              className="rounded border border-line-strong px-3 py-1 text-sm hover:bg-surface-strong"
            >
              다시 시도
            </button>
          ) : (
            <Link to="/" className="text-sm text-blue-600 dark:text-blue-400 hover:underline">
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
            <span className="rounded bg-blue-100 dark:bg-blue-400/15 px-2 py-0.5 text-xs font-medium text-blue-700 dark:text-blue-300">리그장</span>
          )}
          <LeagueBadges rankingMode={league.rankingMode} visibility={league.visibility} joinPolicy={league.joinPolicy} />
          {league.isOwner && (
            <div className="ml-auto flex gap-2">
              <button
                type="button"
                onClick={() => {
                  clearMessage()
                  setSettingsOpen(true)
                }}
                className="rounded border border-line-strong px-3 py-1 text-sm whitespace-nowrap text-fg-soft hover:bg-surface-strong"
              >
                리그 설정
              </button>
              <button
                type="button"
                onClick={() => {
                  clearMessage()
                  setDeleteOpen(true)
                }}
                className="rounded border border-red-300 dark:border-red-400/50 px-3 py-1 text-sm whitespace-nowrap text-red-700 dark:text-red-300 hover:bg-red-50 dark:hover:bg-red-400/10"
              >
                리그 삭제
              </button>
            </div>
          )}
          {league.isMember && !league.isOwner && (
            <button
              type="button"
              onClick={() => {
                clearMessage()
                setLeaveOpen(true)
              }}
              className="ml-auto rounded border border-red-300 dark:border-red-400/50 px-3 py-1 text-sm whitespace-nowrap text-red-700 dark:text-red-300 hover:bg-red-50 dark:hover:bg-red-400/10"
            >
              리그 나가기
            </button>
          )}
        </div>
        <p className="mt-1 text-sm text-muted">
          멤버 {league.memberCount}명 · 플레이어 {league.players.length}/{MAX_PLAYERS_PER_LEAGUE}명
        </p>
        <div className="mt-3 flex flex-wrap items-center gap-x-6 gap-y-2">
          {league.isMember && (
            <InviteCodeBox
              code={league.inviteCode}
              onCopyFailed={() => showError('복사하지 못했습니다. 코드를 직접 선택해 복사해 주세요.')}
              onRegenerate={league.isOwner ? () => setRegenerateOpen(true) : undefined}
            />
          )}
          <span className="text-sm text-muted">
            마지막 갱신: {updatedAt ?? '아직 수집 전'}
          </span>
        </div>
      </header>

      {message?.type === 'success' && <SuccessAlert>{message.content}</SuccessAlert>}
      {message?.type === 'error' && <ErrorAlert message={message.content} />}

      {browsing && (
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-blue-200 dark:border-blue-400/30 bg-blue-50 dark:bg-blue-400/10 px-4 py-3">
          <p className="text-sm text-blue-900 dark:text-blue-100">
            {league.joinPolicy !== 'APPROVAL' && '공개 리그를 둘러보는 중입니다. 참가하면 Riot ID를 등록하고 함께 겨룰 수 있습니다.'}
            {league.joinPolicy === 'APPROVAL' && !league.requestPending &&
              '승인 후 참가 리그입니다. 참가 신청을 하면 리그장이 승인한 뒤 들어올 수 있습니다.'}
            {league.joinPolicy === 'APPROVAL' && league.requestPending &&
              '참가 신청을 보냈습니다. 리그장이 승인하면 들어올 수 있습니다.'}
          </p>
          {league.joinPolicy !== 'APPROVAL' && (
            <button
              type="button"
              onClick={handleJoin}
              disabled={joining}
              className="shrink-0 rounded bg-blue-600 px-4 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              {joining ? '참가하는 중…' : '참가하기'}
            </button>
          )}
          {league.joinPolicy === 'APPROVAL' && !league.requestPending && (
            <button
              type="button"
              onClick={handleRequest}
              disabled={joining}
              className="shrink-0 rounded bg-blue-600 px-4 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60"
            >
              {joining ? '신청하는 중…' : '참가 신청'}
            </button>
          )}
          {league.joinPolicy === 'APPROVAL' && league.requestPending && (
            <button
              type="button"
              onClick={handleCancelRequest}
              disabled={joining}
              className="shrink-0 rounded border border-line-strong bg-surface px-4 py-1.5 text-sm text-fg-soft hover:bg-surface-strong disabled:opacity-60"
            >
              {joining ? '취소하는 중…' : '신청 취소'}
            </button>
          )}
        </div>
      )}

      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">
          {rankingView === 'current' && rankingModeLabel(ranking.rankingMode)}
          {rankingView === 'past' && '지난 기록'}
          {rankingView === 'fame' && '명예의 전당'}
        </h2>
        <div role="tablist" aria-label="순위표" className="inline-flex rounded-md border border-line-strong bg-surface p-0.5 text-xs">
          {[
            ['current', '이번 주'],
            ['past', '지난 기록'],
            ['fame', '명예의 전당'],
          ].map(([value, label]) => (
            <button
              key={value}
              type="button"
              role="tab"
              aria-selected={rankingView === value}
              onClick={() => setRankingView(value)}
              className={`rounded px-3 py-1 whitespace-nowrap ${
                rankingView === value ? 'bg-inverse font-medium text-on-inverse' : 'text-fg-soft hover:bg-surface-strong'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>
      {rankingView === 'current' ? (
        <div className="mb-8">
          <p className="mb-2 text-right text-xs text-muted">이번 주: {formatWeekStart(ranking.weekStart)}부터</p>
          <RankingTable
            rankings={ranking.rankings}
            isOwner={league.isOwner}
            onRemove={(entry) => {
              clearMessage()
              setRemoveTarget(entry)
            }}
            onSelect={setSelectedPlayer}
            showRecordLinks
          />
        </div>
      ) : rankingView === 'past' ? (
        <div className="mb-8">
          <WeeklyResultView leagueId={leagueId} />
        </div>
      ) : (
        <div className="mb-8">
          <HallOfFameView leagueId={leagueId} />
        </div>
      )}

      {league.isMember && (
        <div className="mb-8 grid items-start gap-4 md:grid-cols-2">
          <AddPlayerForm
            leagueId={leagueId}
            onRegistered={handleRegistered}
            onError={showError}
            onSubmitStart={clearMessage}
          />
          <MemberCard
            leagueId={leagueId}
            isOwner={league.isOwner}
            onChanged={load}
            onKicked={handleKicked}
            onTransferred={handleTransferred}
            onUnbanned={handleUnbanned}
          />
        </div>
      )}

      {settingsOpen && (
        <LeagueSettingsModal
          title="리그 설정"
          submitLabel="저장"
          submittingLabel="저장 중…"
          initial={{
            name: league.name,
            rankingMode: league.rankingMode,
            visibility: league.visibility,
            joinPolicy: league.joinPolicy,
          }}
          onSubmit={handleSaveSettings}
          onClose={() => setSettingsOpen(false)}
        />
      )}

      {selectedPlayer && (
        <PlayerHistoryModal leagueId={leagueId} player={selectedPlayer} onClose={closeHistory} />
      )}

      {leaveOpen && (
        <ConfirmModal
          title="리그에서 나갈까요?"
          confirmLabel="나가기"
          confirmingLabel="나가는 중…"
          onConfirm={handleLeave}
          onClose={() => setLeaveOpen(false)}
        >
          <p className="mb-2 font-semibold break-all">{league.name}</p>
          <p>
            내 리그 목록에서 사라집니다. 내가 등록한 Riot ID는 리그에 남습니다.
            {league.visibility === 'PUBLIC'
              ? ' 공개 리그라 나중에 다시 참가할 수 있습니다.'
              : ' 다시 들어오려면 초대 코드가 필요합니다.'}
          </p>
        </ConfirmModal>
      )}

      {removeTarget && (
        <ConfirmModal
          title="플레이어를 삭제할까요?"
          confirmLabel="삭제"
          confirmingLabel="삭제 중…"
          onConfirm={handleRemove}
          onClose={() => setRemoveTarget(null)}
        >
          <p className="mb-2 font-semibold break-all">{removeTarget.riotId}</p>
          <p>이 리그의 순위표에서 빠집니다. 랭크 기록은 지워지지 않고, 다시 등록할 수 있습니다.</p>
        </ConfirmModal>
      )}

      {regenerateOpen && (
        <ConfirmModal
          title="초대 코드를 새로 만들까요?"
          confirmLabel="예"
          confirmingLabel="만드는 중…"
          cancelLabel="아니오"
          tone="neutral"
          onConfirm={handleRegenerate}
          onClose={() => setRegenerateOpen(false)}
        >
          <p>현재 코드는 비활성화하고, 새로운 코드를 생성합니다.</p>
        </ConfirmModal>
      )}

      {deleteOpen && (
        <ConfirmModal
          title="리그를 삭제할까요?"
          confirmLabel="삭제"
          confirmingLabel="삭제 중…"
          onConfirm={handleDeleteLeague}
          onClose={() => setDeleteOpen(false)}
        >
          <p className="mb-2 font-semibold break-all">{league.name}</p>
          <p>
            멤버 {league.memberCount}명의 참가 기록과 플레이어 {league.players.length}명의 등록이 모두 지워집니다.
            <strong className="text-red-700 dark:text-red-300"> 되돌릴 수 없습니다.</strong>
          </p>
        </ConfirmModal>
      )}
    </section>
  )
}
