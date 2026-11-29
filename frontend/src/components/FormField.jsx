/**
 * 라벨 + 입력 칸 + (있으면) 칸 아래 오류 문구.
 * 나머지 속성(type, value, onChange, autoComplete 등)은 그대로 input에 넘긴다. className은 기본 모양 뒤에 덧붙인다(T3-5).
 * aria-invalid·aria-describedby: 화면 낭독기가 어느 칸이 왜 틀렸는지 읽을 수 있게 한다.
 */
export default function FormField({ id, label, error, className = '', ...inputProps }) {
  const errorId = `${id}-error`
  return (
    <div className="mb-4">
      <label htmlFor={id} className="mb-1 block text-sm font-medium">
        {label}
      </label>
      <input
        id={id}
        name={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        className={`w-full rounded border px-3 py-2 text-sm outline-none focus:ring-2 ${
          error ? 'border-red-400 dark:border-red-400/50 focus:ring-red-200 dark:focus:ring-red-400/40' : 'border-line-strong focus:ring-blue-200 dark:focus:ring-blue-400/40'
        } ${className}`}
        {...inputProps}
      />
      {error && (
        <p id={errorId} className="mt-1 text-xs text-red-600 dark:text-red-400">
          {error}
        </p>
      )}
    </div>
  )
}
