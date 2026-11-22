import { useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { createLeague } from '../api/league.js'
import { LEAGUE_NAME_MAX, MAX_OWNED_LEAGUES } from '../constants.js'
import ErrorAlert from './ErrorAlert.jsx'
import FormField from './FormField.jsx'
import SubmitButton from './SubmitButton.jsx'

/**
 * 리그 만들기 폼 (명세 §9.4, §8.2 POST /api/leagues).
 * - 이름은 앞뒤 공백을 지우고, 비었거나 30자를 넘으면 화면에서 바로 알려 준다 (서버와 같은 규칙)
 * - 만든 개수 안내만 하고 버튼은 막지 않는다. 5개를 넘으면 서버의 LEAGUE_LIMIT_EXCEEDED 메시지를 보여 준다
 * - 성공하면 입력 칸을 비우고 onCreated(응답)를 부른다. 목록 화면에 머문다 (사용자 결정)
 */
export default function CreateLeagueForm({ ownedCount, onCreated, onSubmitStart }) {
  const [name, setName] = useState('')
  const [fieldError, setFieldError] = useState('')
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const trimmed = name.trim()
    setServerError('')
    if (!trimmed) {
      setFieldError('리그 이름을 입력해 주세요.')
      return
    }
    if (trimmed.length > LEAGUE_NAME_MAX) {
      setFieldError(`리그 이름은 ${LEAGUE_NAME_MAX}자 이하여야 합니다.`)
      return
    }
    setFieldError('')
    onSubmitStart?.()

    setSubmitting(true)
    try {
      const created = await createLeague(trimmed)
      setName('')
      onCreated(created)
    } catch (error) {
      setServerError(getErrorMessage(error))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="rounded-lg border border-gray-200 bg-white p-4 shadow-sm">
      <h2 className="mb-1 font-semibold">리그 만들기</h2>
      <p className="mb-3 text-xs text-gray-500">
        리그는 최대 {MAX_OWNED_LEAGUES}개까지 만들 수 있습니다 (지금 {ownedCount}개)
      </p>
      <ErrorAlert message={serverError} />
      <FormField
        id="leagueName"
        label="리그 이름"
        type="text"
        autoComplete="off"
        placeholder="예: 우리 동네 솔랭 리그"
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={fieldError}
      />
      <SubmitButton loading={submitting} loadingText="만드는 중…">
        만들기
      </SubmitButton>
    </form>
  )
}
