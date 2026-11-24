import { useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import { registerPlayer } from '../api/league.js'
import FormField from './FormField.jsx'
import SubmitButton from './SubmitButton.jsx'

// 서버(LeaguePlayerRegisterRequest)와 같은 규칙
const GAME_NAME_MAX = 20
const TAG_LINE_MAX = 10

// 사용자별 등록 호출 제한(T4-2, 429). 서버 메시지가 이미 완결된 안내라 "등록하지 못했습니다:"를 붙이지 않는다 (사용자 요청)
const REGISTER_RATE_LIMITED = 'REGISTER_RATE_LIMITED'

/**
 * "이름#태그"를 이름과 태그로 나눈다. 앞뒤 공백은 지운다. 형식이 틀리면 { error }.
 * Riot 게임 이름에는 #이 들어갈 수 없어서 #은 정확히 한 번만 있어야 한다.
 */
export function parseRiotId(input) {
  const text = input.trim()
  if (!text) {
    return { error: 'Riot ID를 입력해 주세요.' }
  }
  const parts = text.split('#')
  if (parts.length !== 2) {
    return { error: "Riot ID를 '이름#태그' 형식으로 입력해 주세요. 예: Hide on bush#KR1" }
  }
  const gameName = parts[0].trim()
  const tagLine = parts[1].trim()
  if (!gameName || !tagLine) {
    return { error: "Riot ID를 '이름#태그' 형식으로 입력해 주세요. 예: Hide on bush#KR1" }
  }
  if (gameName.length > GAME_NAME_MAX) {
    return { error: `게임 이름은 ${GAME_NAME_MAX}자 이하여야 합니다.` }
  }
  if (tagLine.length > TAG_LINE_MAX) {
    return { error: `태그는 ${TAG_LINE_MAX}자 이하여야 합니다.` }
  }
  return { gameName, tagLine }
}

/**
 * Riot ID 등록 폼 (명세 §9.4, §8.3). 리그 멤버 누구나 등록할 수 있다.
 * - 칸 하나에 "이름#태그"로 입력한다 (친구들이 ID를 이 모양으로 주고받기 때문)
 * - 서버가 Riot에 물어보므로 몇 초 걸릴 수 있어 "등록 중…" 동안 버튼을 막는다
 * - 성공·서버 오류는 화면 위쪽 한 자리에 보여 준다(onRegistered, onError). 입력 형식 문제는 칸 아래
 * - "등록한 이후의 게임부터 반영됩니다" 안내 (Riot API는 현재 랭크만 줘서 과거 점수를 알 수 없음, 사용자 요청)
 */
export default function AddPlayerForm({ leagueId, onRegistered, onError, onSubmitStart }) {
  const [riotId, setRiotId] = useState('')
  const [fieldError, setFieldError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const parsed = parseRiotId(riotId)
    if (parsed.error) {
      setFieldError(parsed.error)
      return
    }
    setFieldError('')
    onSubmitStart?.()

    setSubmitting(true)
    try {
      const registered = await registerPlayer(leagueId, parsed.gameName, parsed.tagLine)
      setRiotId('')
      onRegistered(registered)
    } catch (error) {
      const message = getErrorMessage(error)
      onError(error?.response?.data?.code === REGISTER_RATE_LIMITED ? message : `등록하지 못했습니다: ${message}`)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="rounded-lg border border-gray-200 bg-white p-4 shadow-sm">
      <h2 className="mb-1 font-semibold">Riot ID 등록</h2>
      <p className="mb-3 text-xs text-gray-500">
        등록한 이후의 게임부터 반영됩니다. 랭크는 다음 수집 때(최대 10분) 표시됩니다.
      </p>
      <FormField
        id="riotId"
        label="Riot ID (이름#태그)"
        type="text"
        autoComplete="off"
        spellCheck={false}
        placeholder="예: Hide on bush#KR1"
        value={riotId}
        onChange={(event) => setRiotId(event.target.value)}
        error={fieldError}
      />
      <SubmitButton loading={submitting} loadingText="등록 중…">
        등록하기
      </SubmitButton>
    </form>
  )
}
