import { useEffect, useId, useRef, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import {
  DEFAULT_JOIN_POLICY,
  DEFAULT_RANKING_MODE,
  DEFAULT_VISIBILITY,
  JOIN_POLICIES,
  LEAGUE_NAME_MAX,
  RANKING_MODES,
  VISIBILITIES,
} from '../constants.js'
import ErrorAlert from './ErrorAlert.jsx'
import FormField from './FormField.jsx'

/**
 * 라디오 묶음: 선택지마다 이름과 한 줄 설명.
 * 화면 낭독기에는 이름("티어 랭킹")을 선택지 이름으로, 설명은 따로(aria-describedby) 읽히게 한다
 */
function OptionGroup({ legend, name, options, value, onChange }) {
  const baseId = useId()
  return (
    <fieldset className="mb-4">
      <legend className="mb-1 text-sm font-medium">{legend}</legend>
      <div className="space-y-2">
        {options.map((option) => {
          const labelId = `${baseId}-${option.value}-label`
          const descriptionId = `${baseId}-${option.value}-description`
          return (
            <label
              key={option.value}
              className={`flex cursor-pointer items-start gap-2 rounded border px-3 py-2 ${
                value === option.value ? 'border-blue-400 dark:border-blue-400/50 bg-blue-50 dark:bg-blue-400/10' : 'border-line hover:bg-surface-muted'
              }`}
            >
              <input
                type="radio"
                name={name}
                value={option.value}
                checked={value === option.value}
                onChange={() => onChange(option.value)}
                aria-labelledby={labelId}
                aria-describedby={descriptionId}
                className="mt-1"
              />
              <span>
                <span id={labelId} className="block text-sm font-medium">{option.label}</span>
                <span id={descriptionId} className="block text-xs text-muted">{option.description}</span>
              </span>
            </label>
          )
        })}
      </div>
    </fieldset>
  )
}

/**
 * 리그 만들기·리그 설정 창 (T4-4). 두 경우가 같은 모양이라 하나로 쓴다.
 * - 이름(1~30자, 서버와 같은 규칙), 랭킹 방식(주간 상승량/티어), 공개 여부(비공개/공개),
 *   공개를 고르면 참가 방식(자유 참가/승인 후 참가, T4-6). 비공개로 두면 참가 방식은 지금 값 그대로 보낸다
 * - 공개를 고르면 Riot ID와 순위가 모두에게 보인다는 안내 (README "본인 동의 후 등록" 원칙)
 * - onSubmit(settings)는 서버에 보내는 함수(Promise). 실패하면 창 안에 오류를 보여 준다
 *   (창이 위쪽 안내 자리를 가리므로). 성공하면 부른 쪽이 창을 닫고 위쪽에 안내한다
 * - 닫기: 취소·✕·Esc·창 바깥 클릭 (보내는 중에는 닫지 않음). 열리면 이름 칸에 초점, 닫으면 원래 자리로
 */
export default function LeagueSettingsModal({ title, submitLabel, submittingLabel, initial, onSubmit, onClose }) {
  const [name, setName] = useState(initial?.name ?? '')
  const [rankingMode, setRankingMode] = useState(initial?.rankingMode ?? DEFAULT_RANKING_MODE)
  const [visibility, setVisibility] = useState(initial?.visibility ?? DEFAULT_VISIBILITY)
  const [joinPolicy, setJoinPolicy] = useState(initial?.joinPolicy ?? DEFAULT_JOIN_POLICY)
  const [fieldError, setFieldError] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const nameInputRef = useRef(null)
  const titleId = useId()

  // 보내는 중에는 닫히지 않게: Esc·바깥 클릭·취소 모두 이 함수를 거친다
  const submittingRef = useRef(false)
  submittingRef.current = submitting
  const closeIfIdle = useRef(onClose)
  closeIfIdle.current = () => {
    if (!submittingRef.current) {
      onClose()
    }
  }

  useEffect(() => {
    const previouslyFocused = document.activeElement
    nameInputRef.current?.focus()
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        closeIfIdle.current()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = previousOverflow
      previouslyFocused?.focus?.()
    }
  }, [])

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    const trimmed = name.trim()
    if (!trimmed) {
      setFieldError('리그 이름을 입력해 주세요.')
      return
    }
    if (trimmed.length > LEAGUE_NAME_MAX) {
      setFieldError(`리그 이름은 ${LEAGUE_NAME_MAX}자 이하여야 합니다.`)
      return
    }
    setFieldError('')
    setError('')
    setSubmitting(true)
    try {
      await onSubmit({ name: trimmed, rankingMode, visibility, joinPolicy })
    } catch (err) {
      setError(getErrorMessage(err))
      setSubmitting(false)
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-3 dark:bg-black/60"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) {
          closeIfIdle.current()
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className="max-h-full w-full max-w-md overflow-y-auto rounded-lg bg-surface p-4 shadow-xl sm:p-5"
      >
        <div className="mb-3 flex items-start justify-between gap-3">
          <h2 id={titleId} className="font-semibold">{title}</h2>
          <button
            type="button"
            onClick={() => closeIfIdle.current()}
            aria-label="닫기"
            className="rounded px-2 py-1 text-muted hover:bg-surface-strong"
          >
            ✕
          </button>
        </div>

        {error && <ErrorAlert message={error} />}

        <form onSubmit={handleSubmit} noValidate>
          <FormField
            ref={nameInputRef}
            id="leagueName"
            label="리그 이름"
            type="text"
            autoComplete="off"
            placeholder="나의 리그"
            value={name}
            onChange={(event) => setName(event.target.value)}
            error={fieldError}
          />
          <OptionGroup legend="랭킹 방식" name="rankingMode" options={RANKING_MODES} value={rankingMode} onChange={setRankingMode} />
          <OptionGroup legend="공개 여부" name="visibility" options={VISIBILITIES} value={visibility} onChange={setVisibility} />
          {visibility === 'PUBLIC' && (
            <OptionGroup legend="참가 방식" name="joinPolicy" options={JOIN_POLICIES} value={joinPolicy} onChange={setJoinPolicy} />
          )}
          {visibility === 'PUBLIC' && (
            <p className="mb-4 rounded border border-amber-200 dark:border-amber-400/30 bg-amber-50 dark:bg-amber-400/10 px-3 py-2 text-xs text-amber-800 dark:text-amber-200">
              공개하면 리그 찾기에 보이고, 이 리그에 등록된 Riot ID와 순위가 로그인한 모든 사용자에게 보입니다.
              Riot ID는 본인에게 동의를 받고 등록해 주세요.
            </p>
          )}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => closeIfIdle.current()}
              disabled={submitting}
              className="rounded border border-line-strong px-4 py-2 text-sm hover:bg-surface-strong disabled:opacity-50"
            >
              취소
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting ? submittingLabel : submitLabel}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
