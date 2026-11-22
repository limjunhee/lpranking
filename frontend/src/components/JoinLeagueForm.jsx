import { useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { joinLeague } from '../api/league.js'
import ErrorAlert from './ErrorAlert.jsx'
import FormField from './FormField.jsx'
import SubmitButton from './SubmitButton.jsx'

/**
 * 초대 코드로 참가 폼 (명세 §9.4, §8.2 POST /api/leagues/join).
 * - 입력하는 대로 대문자로 바꾸고, 보낼 때 앞뒤 공백을 지운다 (서버도 같은 정리를 한다, T1-5)
 * - 길이 검사는 하지 않는다. 틀린 코드는 서버의 "유효하지 않은 초대 코드입니다."(404), 이미 참가한 리그는 409 메시지
 * - 성공하면 입력 칸을 비우고 onJoined(리그 상세 응답)를 부른다. 목록 화면에 머문다 (사용자 결정)
 */
export default function JoinLeagueForm({ onJoined, onSubmitStart }) {
  const [code, setCode] = useState('')
  const [fieldError, setFieldError] = useState('')
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const trimmed = code.trim()
    setServerError('')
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
      setServerError(getErrorMessage(error))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="rounded-lg border border-gray-200 bg-white p-4 shadow-sm">
      <h2 className="mb-1 font-semibold">초대 코드로 참가</h2>
      <p className="mb-3 text-xs text-gray-500">친구에게 받은 8자리 코드를 입력하세요</p>
      <ErrorAlert message={serverError} />
      <FormField
        id="inviteCode"
        label="초대 코드"
        type="text"
        autoComplete="off"
        autoCapitalize="characters"
        spellCheck={false}
        placeholder="예: LE5AZBJG"
        className="font-mono uppercase"
        value={code}
        onChange={(event) => setCode(event.target.value.toUpperCase())}
        error={fieldError}
      />
      <SubmitButton loading={submitting} loadingText="참가하는 중…">
        참가하기
      </SubmitButton>
    </form>
  )
}
