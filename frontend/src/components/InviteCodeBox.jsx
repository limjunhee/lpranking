import { useEffect, useRef, useState } from 'react'

/**
 * 초대 코드와 복사 버튼 (명세 §9.4 "초대 코드 복사 버튼").
 * 클립보드 기능은 HTTPS나 localhost에서만 동작한다. 운영 서버가 HTTPS를 붙이기 전(T3-8 전)에는
 * 실패할 수 있어서, 실패하면 onCopyFailed로 알려 화면이 "직접 복사해 주세요"를 보여 준다.
 * 코드는 select-all이라 한 번 눌러 통째로 선택할 수 있다.
 * 리그장에게는 onRegenerate가 넘어와 "새로 만들기" 버튼이 붙는다(T4-12). 확인 창은 부른 쪽이 띄운다.
 */
export default function InviteCodeBox({ code, onCopyFailed, onRegenerate }) {
  const [copied, setCopied] = useState(false)
  const timerRef = useRef(null)

  useEffect(() => () => clearTimeout(timerRef.current), [])

  const handleCopy = async () => {
    try {
      if (!navigator.clipboard) {
        throw new Error('clipboard not available')
      }
      await navigator.clipboard.writeText(code)
      setCopied(true)
      clearTimeout(timerRef.current)
      timerRef.current = setTimeout(() => setCopied(false), 2000)
    } catch {
      onCopyFailed?.()
    }
  }

  return (
    <div className="flex items-center gap-2 text-sm">
      <span className="text-muted">초대 코드</span>
      <span className="rounded bg-surface-strong px-2 py-1 font-mono font-semibold tracking-wider select-all">{code}</span>
      <button
        type="button"
        onClick={handleCopy}
        className="rounded border border-line-strong px-2 py-1 text-xs hover:bg-surface-strong"
      >
        {copied ? '복사됨' : '복사'}
      </button>
      {onRegenerate && (
        <button
          type="button"
          onClick={onRegenerate}
          className="rounded border border-line-strong px-2 py-1 text-xs whitespace-nowrap hover:bg-surface-strong"
        >
          새로 만들기<span className="sr-only">: 초대 코드</span>
        </button>
      )}
    </div>
  )
}
