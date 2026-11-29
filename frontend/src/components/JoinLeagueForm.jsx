import { useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { joinLeague } from '../api/league.js'
import SubmitButton from './SubmitButton.jsx'

/**
 * 초대 코드로 참가 폼 (명세 §9.4, §8.2 POST /api/leagues/join).
 * - 입력하는 대로 대문자로 바꾸고, 보낼 때 앞뒤 공백을 지운다 (서버도 같은 정리를 한다, T1-5)
 * - 길이 검사는 하지 않는다. 틀린 코드는 서버의 "유효하지 않은 초대 코드입니다."(404), 이미 참가한 리그는 409 메시지
 * - 성공하면 입력 칸을 비우고 onJoined(리그 상세 응답)를 부른다. 목록 화면에 머문다 (사용자 결정)
 * - 서버 오류는 폼 안이 아니라 onError로 넘겨 화면 위쪽 안내 자리에 보여 준다 (성공 안내와 같은 자리, 사용자 결정).
 *   입력 칸 자체의 문제(빈 칸 등)는 그 칸 바로 아래에 보여 준다
 */
export default function JoinLeagueForm({ onJoined, onError, onSubmitStart }) {
  const [code, setCode] = useState('')
  const [fieldError, setFieldError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const trimmed = code.trim()
    if (!trimmed) {
      setFieldError('초대 코드를 입력해 주세요.')
      return
    }
    setFieldError('')
    onSubmitStart?.()

    setSubmitting(true)
    try {
      const joined = await joinLeague(trimmed)
      setCode('')
      onJoined(joined)
    } catch (error) {
      onError(`참가하지 못했습니다: ${getErrorMessage(error)}`)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="flex flex-col rounded-lg border border-line bg-surface p-4 shadow-sm">
      <h2 className="mb-1 font-semibold">초대 코드로 참가</h2>
      <p className="mb-3 text-xs text-muted">친구에게 받은 8자리 코드를 입력하세요</p>
      {/* 입력 칸과 버튼을 카드 아래쪽에 붙여서 왼쪽 "리그 찾기·만들기" 카드의 두 버튼과 높이를 맞춘다 (사용자 요청).
          "초대 코드" 글자는 화면에서 숨기고 화면 낭독기에만 읽힌다 */}
      <div className="mt-auto">
        <label htmlFor="inviteCode" className="sr-only">초대 코드</label>
        <input
          id="inviteCode"
          name="inviteCode"
          type="text"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          placeholder="예: A1B2C3D4"
          value={code}
          onChange={(event) => setCode(event.target.value.toUpperCase())}
          aria-invalid={fieldError ? true : undefined}
          aria-describedby={fieldError ? 'inviteCode-error' : undefined}
          className={`mb-2 w-full rounded border px-4 py-2 font-mono text-sm uppercase outline-none focus:ring-2 ${
            fieldError ? 'border-red-400 dark:border-red-400/50 focus:ring-red-200 dark:focus:ring-red-400/40' : 'border-line-strong focus:ring-blue-200 dark:focus:ring-blue-400/40'
          }`}
        />
        {fieldError && (
          <p id="inviteCode-error" className="-mt-1 mb-2 text-xs text-red-600 dark:text-red-400">
            {fieldError}
          </p>
        )}
        <SubmitButton loading={submitting} loadingText="참가하는 중…">
          참가하기
        </SubmitButton>
      </div>
    </form>
  )
}
