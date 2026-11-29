import { useCallback, useEffect, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import {
  approveJoinRequest,
  fetchBans,
  fetchJoinRequests,
  fetchMembers,
  kickMember,
  rejectJoinRequest,
  transferOwnership,
  unbanMember,
} from '../api/league.js'
import { formatDate, formatDateTime } from '../format.js'
import ConfirmModal from './ConfirmModal.jsx'
import ErrorAlert from './ErrorAlert.jsx'

/**
 * 멤버 카드 (T4-6). 리그 상세에서 Riot ID 등록 카드 옆(좁은 화면은 아래)에 둔다. 리그 멤버에게만 보인다.
 * - 멤버 목록: 리그장이 맨 위, 나머지는 참가한 순서. 닉네임과 "리그장" 표시만(이메일 없음)
 * - 리그장에게만: 대기 중인 참가 신청이 있으면 제목 옆 빨간 "참가 신청 N" 배지 + 카드 맨 위 신청 목록(닉네임·신청 시각·승인/거절)
 * - 승인·거절하면 목록을 다시 불러오고 onChanged()로 상세(멤버 수 등)도 다시 불러오게 한다
 * - 오류는 카드 안에 보여 준다 (승인·거절은 카드 안에서 일어나는 일이라)
 * - 리그장에게만: 리그장이 아닌 멤버 줄마다 "내보내기"(T4-7) → 경고 창 → 성공하면 onKicked(닉네임)
 *   차단에 체크했을 때만 차단 안내 문장을 덧붙인다(체크 안 하면 재참가 안내는 넣지 않음, 사용자 요청)
 * - 리그장에게만: "넘기기"(T4-9) → 경고 창 → 성공하면 onTransferred(닉네임). 부른 쪽이 상세를 다시 불러오면
 *   isOwner가 false가 되어 이 카드도 일반 멤버 화면(버튼·신청 목록 없음)으로 다시 불러온다
 * - 멤버 줄은 좁은 화면에서 버튼이 닉네임 아래로 내려가도록 줄바꿈을 허용한다
 * - 차단(T4-11): 내보내기 경고 창의 "다시 들어오지 못하게 차단" 체크 칸. 체크하면 안내 문구가 차단 안내로 바뀐다(사용자 문구).
 *   리그장에게만 카드 아래 "차단 n명"(펼치기) → 줄마다 "차단 해제" → 경고 창 [아니오] [예] (사용자 문구) → onUnbanned(닉네임)
 */
export default function MemberCard({
  leagueId,
  isOwner,
  onChanged,
  onKicked,
  onTransferred,
  onUnbanned,
}) {
  const [members, setMembers] = useState([])
  const [requests, setRequests] = useState([])
  // 'loading' | 'ready' | 'error'
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')
  const [busyRequestId, setBusyRequestId] = useState(null)
  // 내보내기 경고 창에 띄운 멤버. null이면 창 닫힘
  const [kickTarget, setKickTarget] = useState(null)
  // 리그장 넘기기 경고 창에 띄운 멤버 (T4-9). null이면 창 닫힘
  const [transferTarget, setTransferTarget] = useState(null)
  // 차단 (T4-11): 리그장에게만 불러오는 차단 목록, 내보내기 창의 체크 칸, 해제 경고 창에 띄운 사람, 목록 펼침
  const [bans, setBans] = useState([])
  const [banOnKick, setBanOnKick] = useState(false)
  const [unbanTarget, setUnbanTarget] = useState(null)
  const [bansOpen, setBansOpen] = useState(false)

  const load = useCallback(async () => {
    try {
      const [memberData, requestData, banData] = await Promise.all([
        fetchMembers(leagueId),
        isOwner ? fetchJoinRequests(leagueId) : Promise.resolve([]),
        isOwner ? fetchBans(leagueId) : Promise.resolve([]),
      ])
      setMembers(memberData)
      setRequests(requestData)
      setBans(banData)
      setStatus('ready')
    } catch (err) {
      setError(getErrorMessage(err))
      setStatus('error')
    }
  }, [leagueId, isOwner])

  useEffect(() => {
    load()
  }, [load])

  const handle = async (request, action) => {
    setError('')
    setBusyRequestId(request.requestId)
    try {
      await (action === 'approve'
        ? approveJoinRequest(leagueId, request.requestId)
        : rejectJoinRequest(leagueId, request.requestId))
      await load()
      onChanged?.()
    } catch (err) {
      setError(`${action === 'approve' ? '승인' : '거절'}하지 못했습니다: ${getErrorMessage(err)}`)
    } finally {
      setBusyRequestId(null)
    }
  }

  // 경고 창에서 "내보내기"를 누르면 부른다. 실패하면 경고 창 안에 오류가 나온다(ConfirmModal)
  const handleKick = async () => {
    const target = kickTarget
    const ban = banOnKick
    await kickMember(leagueId, target.userId, ban)
    setKickTarget(null)
    await load()
    onKicked?.(target.nickname, ban)
  }

  const openKick = (member) => {
    setBanOnKick(false)
    setKickTarget(member)
  }

  // 차단 해제 경고 창에서 "예"를 누르면 부른다 (T4-11). 실패하면 경고 창 안에 오류가 나온다(ConfirmModal)
  const handleUnban = async () => {
    const target = unbanTarget
    await unbanMember(leagueId, target.userId)
    setUnbanTarget(null)
    await load()
    onUnbanned?.(target.nickname)
  }

  // 경고 창에서 "넘기기"를 누르면 부른다 (T4-9). 실패하면 경고 창 안에 오류가 나온다(ConfirmModal)
  const handleTransfer = async () => {
    const target = transferTarget
    await transferOwnership(leagueId, target.userId)
    setTransferTarget(null)
    onTransferred?.(target.nickname)
  }

  return (
    <section aria-labelledby="member-card-title" className="rounded-lg border border-line bg-surface p-4 shadow-sm">
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <h2 id="member-card-title" className="font-semibold">
          멤버 {status === 'ready' ? `${members.length}명` : ''}
        </h2>
        {isOwner && requests.length > 0 && (
          <span className="rounded bg-red-100 dark:bg-red-400/15 px-2 py-0.5 text-xs font-medium text-red-700 dark:text-red-300">참가 신청 {requests.length}</span>
        )}
      </div>

      {status === 'loading' && <p className="text-sm text-muted">불러오는 중…</p>}
      {error && <ErrorAlert message={error} />}

      {status === 'ready' && isOwner && requests.length > 0 && (
        <div className="mb-4">
          <h3 className="mb-1 text-xs font-semibold text-muted">참가 신청</h3>
          <ul className="divide-y divide-line-soft rounded border border-red-100 dark:border-red-400/30 bg-red-50/40 dark:bg-red-400/5">
            {requests.map((request) => (
              <li key={request.requestId} className="flex flex-wrap items-center justify-between gap-2 px-3 py-2">
                <div className="min-w-0">
                  <p className="text-sm font-medium break-words break-keep">{request.nickname}</p>
                  <p className="text-xs text-subtle">{formatDateTime(request.requestedAt)} 신청</p>
                </div>
                <div className="flex shrink-0 gap-2">
                  <button
                    type="button"
                    onClick={() => handle(request, 'approve')}
                    disabled={busyRequestId !== null}
                    className="rounded bg-blue-600 px-3 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60"
                  >
                    승인<span className="sr-only">: {request.nickname}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => handle(request, 'reject')}
                    disabled={busyRequestId !== null}
                    className="rounded border border-line-strong px-3 py-1 text-xs text-fg-soft hover:bg-surface-strong disabled:opacity-60"
                  >
                    거절<span className="sr-only">: {request.nickname}</span>
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </div>
      )}

      {status === 'ready' && (
        <div>
          {isOwner && requests.length > 0 && <h3 className="mb-1 text-xs font-semibold text-muted">멤버</h3>}
          <ul className="divide-y divide-line-soft">
            {members.map((member) => (
              <li key={member.userId} className="flex flex-wrap items-center gap-x-2 gap-y-1 py-1.5">
                <span className="min-w-0 text-sm break-words break-keep">{member.nickname}</span>
                {member.owner && (
                  <span className="shrink-0 rounded bg-blue-100 dark:bg-blue-400/15 px-2 py-0.5 text-xs font-medium text-blue-700 dark:text-blue-300">리그장</span>
                )}
                {isOwner && !member.owner && (
                  <div className="ml-auto flex shrink-0 gap-1">
                    <button
                      type="button"
                      onClick={() => setTransferTarget(member)}
                      className="rounded border border-line-strong px-2 py-0.5 text-xs whitespace-nowrap text-fg-soft hover:border-blue-300 dark:hover:border-blue-400/50 hover:text-blue-700 dark:hover:text-blue-300"
                    >
                      넘기기<span className="sr-only">: {member.nickname}에게 리그장</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => openKick(member)}
                      className="rounded border border-line-strong px-2 py-0.5 text-xs whitespace-nowrap text-fg-soft hover:border-red-300 dark:hover:border-red-400/50 hover:text-red-600 dark:hover:text-red-400"
                    >
                      내보내기<span className="sr-only">: {member.nickname}</span>
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}

      {status === 'ready' && isOwner && bans.length > 0 && (
        <div className="mt-3 border-t border-line-soft pt-3">
          <button
            type="button"
            onClick={() => setBansOpen((open) => !open)}
            aria-expanded={bansOpen}
            aria-controls="member-card-bans"
            className="text-xs font-semibold text-muted hover:text-fg"
          >
            {bansOpen ? '▾' : '▸'} 차단 {bans.length}명
          </button>
          {bansOpen && (
            <ul id="member-card-bans" className="mt-1 divide-y divide-line-soft">
              {bans.map((ban) => (
                <li key={ban.userId} className="flex flex-wrap items-center gap-x-2 gap-y-1 py-1.5">
                  <div className="min-w-0">
                    <p className="text-sm break-words break-keep">{ban.nickname}</p>
                    <p className="text-xs text-subtle">{formatDate(ban.bannedAt)} 차단</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => setUnbanTarget(ban)}
                    className="ml-auto shrink-0 rounded border border-line-strong px-2 py-0.5 text-xs whitespace-nowrap text-fg-soft hover:bg-surface-strong"
                  >
                    차단 해제<span className="sr-only">: {ban.nickname}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {kickTarget && (
        <ConfirmModal
          title="멤버를 내보낼까요?"
          confirmLabel="내보내기"
          confirmingLabel="내보내는 중…"
          onConfirm={handleKick}
          onClose={() => setKickTarget(null)}
        >
          <p className="mb-2 font-semibold break-all">{kickTarget.nickname}</p>
          <p className="mb-3">
            이 유저의 내 리그 목록에서 이 리그가 사라집니다. 이 유저가 등록한 Riot ID는 리그에 남습니다.{' '}
            {banOnKick && '차단된 유저는 차단 해제 전까지 다시 이 리그에 참여할 수 없습니다.'}
          </p>
          <label className="flex items-center gap-2 text-sm text-fg">
            <input
              type="checkbox"
              checked={banOnKick}
              onChange={(event) => setBanOnKick(event.target.checked)}
              className="h-4 w-4 accent-red-600"
            />
            다시 들어오지 못하게 차단
          </label>
        </ConfirmModal>
      )}

      {unbanTarget && (
        <ConfirmModal
          title={`${unbanTarget.nickname}님의 차단을 해제할까요?`}
          confirmLabel="예"
          confirmingLabel="해제하는 중…"
          cancelLabel="아니오"
          onConfirm={handleUnban}
          onClose={() => setUnbanTarget(null)}
        >
          <p>해제하면 초대 코드나 참가하기로 다시 이 리그에 들어올 수 있습니다.</p>
        </ConfirmModal>
      )}

      {transferTarget && (
        <ConfirmModal
          title="리그장을 넘길까요?"
          confirmLabel="넘기기"
          confirmingLabel="넘기는 중…"
          onConfirm={handleTransfer}
          onClose={() => setTransferTarget(null)}
        >
          <p className="mb-2 font-semibold break-all">{transferTarget.nickname}</p>
          <p>
            리그장 권한을 넘기면 리그 설정·삭제, 멤버 내보내기, 플레이어 삭제, 참가 신청 승인을 더 이상 할 수 없습니다.
          </p>
        </ConfirmModal>
      )}
    </section>
  )
}
