import { useCallback, useEffect, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { approveJoinRequest, fetchJoinRequests, fetchMembers, rejectJoinRequest } from '../api/league.js'
import { formatDateTime } from '../format.js'
import ErrorAlert from './ErrorAlert.jsx'

/**
 * 멤버 카드 (T4-6). 리그 상세에서 Riot ID 등록 카드 옆(좁은 화면은 아래)에 둔다. 리그 멤버에게만 보인다.
 * - 멤버 목록: 리그장이 맨 위, 나머지는 참가한 순서. 닉네임과 "리그장" 표시만(이메일 없음)
 * - 리그장에게만: 대기 중인 참가 신청이 있으면 제목 옆 빨간 "참가 신청 N" 배지 + 카드 맨 위 신청 목록(닉네임·신청 시각·승인/거절)
 * - 승인·거절하면 목록을 다시 불러오고 onChanged()로 상세(멤버 수 등)도 다시 불러오게 한다
 * - 오류는 카드 안에 보여 준다 (승인·거절은 카드 안에서 일어나는 일이라)
 */
export default function MemberCard({ leagueId, isOwner, onChanged }) {
  const [members, setMembers] = useState([])
  const [requests, setRequests] = useState([])
  // 'loading' | 'ready' | 'error'
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')
  const [busyRequestId, setBusyRequestId] = useState(null)

  const load = useCallback(async () => {
    try {
      const [memberData, requestData] = await Promise.all([
        fetchMembers(leagueId),
        isOwner ? fetchJoinRequests(leagueId) : Promise.resolve([]),
      ])
      setMembers(memberData)
      setRequests(requestData)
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

  return (
    <section aria-labelledby="member-card-title" className="rounded-lg border border-gray-200 bg-white p-4 shadow-sm">
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <h2 id="member-card-title" className="font-semibold">
          멤버 {status === 'ready' ? `${members.length}명` : ''}
        </h2>
        {isOwner && requests.length > 0 && (
          <span className="rounded bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">참가 신청 {requests.length}</span>
        )}
      </div>

      {status === 'loading' && <p className="text-sm text-gray-500">불러오는 중…</p>}
      {error && <ErrorAlert message={error} />}

      {status === 'ready' && isOwner && requests.length > 0 && (
        <div className="mb-4">
          <h3 className="mb-1 text-xs font-semibold text-gray-500">참가 신청</h3>
          <ul className="divide-y divide-gray-100 rounded border border-red-100 bg-red-50/40">
            {requests.map((request) => (
              <li key={request.requestId} className="flex flex-wrap items-center justify-between gap-2 px-3 py-2">
                <div className="min-w-0">
                  <p className="text-sm font-medium break-words break-keep">{request.nickname}</p>
                  <p className="text-xs text-gray-400">{formatDateTime(request.requestedAt)} 신청</p>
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
                    className="rounded border border-gray-300 px-3 py-1 text-xs text-gray-700 hover:bg-gray-100 disabled:opacity-60"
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
          {isOwner && requests.length > 0 && <h3 className="mb-1 text-xs font-semibold text-gray-500">멤버</h3>}
          <ul className="divide-y divide-gray-100">
            {members.map((member) => (
              <li key={member.userId} className="flex items-center gap-2 py-1.5">
                <span className="text-sm break-words break-keep">{member.nickname}</span>
                {member.owner && (
                  <span className="shrink-0 rounded bg-blue-100 px-2 py-0.5 text-xs font-medium text-blue-700">리그장</span>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  )
}
