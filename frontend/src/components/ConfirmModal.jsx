import { useEffect, useId, useRef, useState } from 'react'

import { getErrorMessage } from '../api/client.js'
import ErrorAlert from './ErrorAlert.jsx'

/**
 * 되돌릴 수 없는 일을 하기 전의 확인 창 (리그 삭제 등). 브라우저 기본 확인 창(window.confirm) 대신 쓴다.
 * - title, children(설명), confirmLabel·confirmingLabel(빨간 버튼), cancelLabel(기본 "취소", 차단 해제는 "아니오"), tone("danger" | "neutral"), onConfirm(Promise), onClose
 * - 열리면 "취소"에 초점: 실수로 Enter를 눌러도 지워지지 않게
 * - onConfirm이 실패하면 창 안에 오류를 보여 주고 창은 그대로 둔다. 성공하면 부른 쪽이 화면을 옮기거나 창을 닫는다
 * - 닫기: 취소·Esc·창 바깥 클릭 (진행 중에는 닫지 않음). 닫으면 원래 누른 버튼으로 초점을 돌려준다
 */
export default function ConfirmModal({
  title,
  children,
  confirmLabel,
  confirmingLabel,
  cancelLabel = '취소',
  tone = 'danger',
  onConfirm,
  onClose,
}) {
  // tone: 'danger'(기본, 빨간 제목·빨간 확인 버튼) | 'neutral'(T4-12 초대 코드 새로 만들기: 기본 글자색 제목, 두 버튼 모두 흰색)
  const neutral = tone === 'neutral'
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const cancelRef = useRef(null)
  const titleId = useId()
  const descriptionId = useId()

  // 진행 중에는 닫히지 않게: Esc·바깥 클릭·취소 모두 이 함수를 거친다
  const busyRef = useRef(false)
  busyRef.current = busy
  const closeRef = useRef(onClose)
  closeRef.current = () => {
    if (!busyRef.current) {
      onClose()
    }
  }

  useEffect(() => {
    const previouslyFocused = document.activeElement
    cancelRef.current?.focus()
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        closeRef.current()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = previousOverflow
      previouslyFocused?.focus?.()
    }
  }, [])

  const handleConfirm = async () => {
    if (busy) {
      return
    }
    setError('')
    setBusy(true)
    try {
      await onConfirm()
    } catch (err) {
      setError(getErrorMessage(err))
      setBusy(false)
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-3 dark:bg-black/60"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) {
          closeRef.current()
        }
      }}
    >
      <div
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descriptionId}
        className="w-full max-w-sm rounded-lg bg-surface p-4 shadow-xl sm:p-5"
      >
        <h2 id={titleId} className={`mb-2 font-semibold ${neutral ? 'text-fg' : 'text-red-700 dark:text-red-300'}`}>{title}</h2>
        <div id={descriptionId} className="mb-4 text-sm text-fg-soft">{children}</div>
        {error && <ErrorAlert message={error} />}
        <div className="flex justify-end gap-2">
          <button
            ref={cancelRef}
            type="button"
            onClick={() => closeRef.current()}
            disabled={busy}
            className="rounded border border-line-strong px-4 py-2 text-sm hover:bg-surface-strong disabled:opacity-50"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            onClick={handleConfirm}
            disabled={busy}
            className={
              neutral
                ? 'rounded border border-line-strong bg-surface px-4 py-2 text-sm font-medium text-fg hover:bg-surface-strong disabled:opacity-60'
                : 'rounded bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 disabled:opacity-60'
            }
          >
            {busy ? confirmingLabel : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
