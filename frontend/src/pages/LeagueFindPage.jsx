import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'

import { getErrorMessage } from '../api/client.js'
import { cancelJoinRequest, fetchPublicLeagues, joinPublicLeague, requestJoin } from '../api/league.js'
import ErrorAlert from '../components/ErrorAlert.jsx'
import LeagueBadges from '../components/LeagueBadges.jsx'
import SuccessAlert from '../components/SuccessAlert.jsx'
import { LEAGUE_NAME_MAX, MAX_PLAYERS_PER_LEAGUE } from '../constants.js'
import { formatDate } from '../format.js'

/**
 * 리그 찾기 (T4-5, /leagues/find). 로그인한 사람만.
 * - 공개 리그를 최신순으로 한 페이지 20개. 이름 검색은 "검색" 버튼이나 Enter로 (입력할 때마다 요청하지 않게)
 * - 카드: 이름(누르면 리그 상세. 멤버가 아니어도 읽기 전용으로 볼 수 있음), 티어 랭킹 배지, 리그장, 멤버·플레이어 수, 만든 날
 * - 이미 들어간 리그는 "참가함", 아니면 "참가하기"(초대 코드 없이 바로). 결과는 위쪽 한 자리 (T3-5와 같은 방식)
 * - 승인 후 참가 리그(T4-6)는 "참가 신청", 신청해 두었으면 "신청 중 · 취소"
 * - 아래: 이전 / 다음, "2 / 5 페이지"
 */
export default function LeagueFindPage() {
  const [input, setInput] = useState('')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const [result, setResult] = useState(null)
  // 'loading' | 'ready' | 'error'
  const [loadStatus, setLoadStatus] = useState('loading')
  const [loadError, setLoadError] = useState('')
  const [message, setMessage] = useState(null)
  const [joiningId, setJoiningId] = useState(null)

  const load = useCallback(async () => {
    try {
      setResult(await fetchPublicLeagues({ q: query, page }))
      setLoadStatus('ready')
    } catch (error) {
      setLoadError(getErrorMessage(error))
      setLoadStatus('error')
    }
  }, [query, page])

  useEffect(() => {
    setLoadStatus('loading')
    load()
  }, [load])

  const handleSearch = (event) => {
    event.preventDefault()
    setMessage(null)
    setPage(0)
    setQuery(input.trim())
  }

  const handleJoin = async (league) => {
    setMessage(null)
    setJoiningId(league.id)
    try {
      await joinPublicLeague(league.id)
      setMessage({
        type: 'success',
        content: (
          <>
            <strong className="break-all">{league.name}</strong>에 참가했습니다.{' '}
            <Link to={`/leagues/${league.id}`} className="font-medium underline">리그로 가기</Link>
          </>
        ),
      })
      await load()
    } catch (error) {
      setMessage({ type: 'error', content: `참가하지 못했습니다: ${getErrorMessage(error)}` })
    } finally {
      setJoiningId(null)
    }
  }

  // 승인 후 참가 리그(T4-6): 신청·취소. 결과는 위쪽 한 자리에, 목록은 다시 불러와 버튼 상태를 바꾼다
  const handleRequest = async (league, cancel) => {
    setMessage(null)
    setJoiningId(league.id)
    try {
      if (cancel) {
        await cancelJoinRequest(league.id)
        setMessage({ type: 'success', content: <><strong className="break-all">{league.name}</strong> 참가 신청을 취소했습니다.</> })
      } else {
        await requestJoin(league.id)
        setMessage({
          type: 'success',
          content: <><strong className="break-all">{league.name}</strong>에 참가 신청을 보냈습니다. 리그장이 승인하면 내 리그 목록에 나타납니다.</>,
        })
      }
      await load()
    } catch (error) {
      setMessage({ type: 'error', content: `${cancel ? '신청을 취소하지' : '참가 신청하지'} 못했습니다: ${getErrorMessage(error)}` })
    } finally {
      setJoiningId(null)
    }
  }

  const leagues = result?.leagues ?? []
  const totalPages = result?.totalPages ?? 0

  return (
    <section>
      <Link to="/" className="text-sm text-blue-600 dark:text-blue-400 hover:underline">
        ← 내 리그
      </Link>
      <h1 className="mt-2 mb-1 text-xl font-bold">리그 찾기</h1>
      <p className="mb-4 text-sm text-muted">
        공개된 리그를 둘러보고 바로 참가할 수 있습니다. 리그를 누르면 순위표를 먼저 볼 수 있습니다.
      </p>

      <form onSubmit={handleSearch} role="search" className="mb-4 flex gap-2">
        <label htmlFor="leagueSearch" className="sr-only">리그 이름 검색</label>
        <input
          id="leagueSearch"
          type="search"
          value={input}
          maxLength={LEAGUE_NAME_MAX}
          onChange={(event) => setInput(event.target.value)}
          placeholder="리그 이름으로 검색"
          className="min-w-0 flex-1 rounded border border-line-strong px-3 py-2 text-sm outline-none focus:ring-2 focus:ring-blue-200 dark:focus:ring-blue-400/40"
        />
        <button type="submit" className="shrink-0 rounded bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700">
          검색
        </button>
      </form>

      {message?.type === 'success' && <SuccessAlert>{message.content}</SuccessAlert>}
      {message?.type === 'error' && <ErrorAlert message={message.content} />}

      {loadStatus === 'loading' && <p className="text-sm text-muted">불러오는 중…</p>}
      {loadStatus === 'error' && (
        <div>
          <ErrorAlert message={loadError} />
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
        </div>
      )}

      {loadStatus === 'ready' && leagues.length === 0 && (
        <p className="rounded-lg border border-dashed border-line-strong p-6 text-center text-sm text-muted">
          {query ? `"${query}"에 맞는 공개 리그가 없습니다.` : '아직 공개된 리그가 없습니다.'}
        </p>
      )}

      {loadStatus === 'ready' && leagues.length > 0 && (
        <>
          <ul className="grid gap-3 md:grid-cols-2">
            {leagues.map((league) => (
              <li key={league.id} className="flex flex-col rounded-lg border border-line bg-surface p-4 shadow-sm">
                {/* 배지는 이름 아래 줄에 (내 리그 카드와 같은 이유: 긴 배지가 이름을 좁히지 않게) */}
                <Link to={`/leagues/${league.id}`} className="mb-1 font-semibold break-words break-keep hover:underline">
                  {league.name}
                </Link>
                <div className="mb-1 flex flex-wrap gap-1">
                  <LeagueBadges rankingMode={league.rankingMode} joinPolicy={league.joinPolicy} publicOnly />
                </div>
                <p className="text-sm text-muted">
                  리그장 <span className="break-keep">{league.ownerNickname}</span> · 멤버 {league.memberCount}명 · 플레이어{' '}
                  {league.playerCount}/{MAX_PLAYERS_PER_LEAGUE}명
                </p>
                <p className="mb-3 text-xs text-subtle">만든 날 {formatDate(league.createdAt)}</p>
                <div className="mt-auto">
                  {league.joined ? (
                    <Link
                      to={`/leagues/${league.id}`}
                      className="block rounded border border-line-strong px-3 py-1.5 text-center text-sm text-fg-soft hover:bg-surface-muted"
                    >
                      참가함 · 리그로 가기
                      <span className="sr-only">: {league.name}</span>
                    </Link>
                  ) : league.joinPolicy === 'APPROVAL' && league.requested ? (
                    <button
                      type="button"
                      onClick={() => handleRequest(league, true)}
                      disabled={joiningId !== null}
                      className="w-full rounded border border-line-strong px-3 py-1.5 text-sm text-fg-soft hover:bg-surface-muted disabled:opacity-60"
                    >
                      {joiningId === league.id ? '취소하는 중…' : '신청 중 · 취소'}
                      <span className="sr-only">: {league.name}</span>
                    </button>
                  ) : league.joinPolicy === 'APPROVAL' ? (
                    <button
                      type="button"
                      onClick={() => handleRequest(league, false)}
                      disabled={joiningId !== null}
                      className="w-full rounded bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60"
                    >
                      {joiningId === league.id ? '신청하는 중…' : '참가 신청'}
                      <span className="sr-only">: {league.name}</span>
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => handleJoin(league)}
                      disabled={joiningId !== null}
                      className="w-full rounded bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-60"
                    >
                      {joiningId === league.id ? '참가하는 중…' : '참가하기'}
                      {/* 화면 낭독기용: 같은 버튼이 여러 개라 어느 리그인지 함께 읽히게 */}
                      <span className="sr-only">: {league.name}</span>
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>

          {totalPages > 1 && (
            <nav aria-label="페이지" className="mt-4 flex items-center justify-center gap-3 text-sm">
              <button
                type="button"
                onClick={() => setPage((current) => current - 1)}
                disabled={page === 0}
                className="rounded border border-line-strong px-3 py-1 hover:bg-surface-strong disabled:opacity-40"
              >
                이전
              </button>
              <span className="text-fg-soft">
                {page + 1} / {totalPages} 페이지
              </span>
              <button
                type="button"
                onClick={() => setPage((current) => current + 1)}
                disabled={page + 1 >= totalPages}
                className="rounded border border-line-strong px-3 py-1 hover:bg-surface-strong disabled:opacity-40"
              >
                다음
              </button>
            </nav>
          )}
        </>
      )}
    </section>
  )
}
