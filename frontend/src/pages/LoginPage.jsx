import { useState } from 'react'
import { Link, useLocation } from 'react-router'

import { getErrorMessage } from '../api/client.js'
import AuthCard from '../components/AuthCard.jsx'
import ErrorAlert from '../components/ErrorAlert.jsx'
import FormField from '../components/FormField.jsx'
import SubmitButton from '../components/SubmitButton.jsx'
import { useAuth } from '../hooks/useAuth.jsx'

const EMAIL_PATTERN = /^\S+@\S+$/

/**
 * 로그인 (명세 §9.3 /login, §8.1).
 * - 입력 검사는 빈 칸과 이메일 형식만. 비밀번호 길이 같은 가입 규칙은 검사하지 않는다
 *   (명세 §8.1: 로그인 응답으로 가입 규칙을 유추할 수 없게. 틀리면 서버가 그냥 "이메일 또는 비밀번호가 올바르지 않습니다").
 * - 성공하면 로그인 상태가 바뀌고, PublicOnly가 원래 가려던 주소(없으면 내 리그 목록 /)로 옮긴다.
 */
export default function LoginPage() {
  const { login } = useAuth()
  const location = useLocation()
  // 회원가입은 됐는데 자동 로그인이 실패했을 때 SignupPage가 넘겨주는 안내
  const notice = location.state?.notice

  const [email, setEmail] = useState(location.state?.email ?? '')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const validate = (trimmedEmail) => {
    const errors = {}
    if (!trimmedEmail) {
      errors.email = '이메일을 입력해 주세요.'
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      errors.email = '올바른 이메일 형식이 아닙니다.'
    }
    if (!password) {
      errors.password = '비밀번호를 입력해 주세요.'
    }
    return errors
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    // 이메일 앞뒤 공백은 지운다. 비밀번호는 공백도 비밀번호의 일부일 수 있어서 그대로 보낸다
    const trimmedEmail = email.trim()
    const errors = validate(trimmedEmail)
    setFieldErrors(errors)
    setServerError('')
    if (Object.keys(errors).length > 0) {
      return
    }

    setSubmitting(true)
    try {
      await login(trimmedEmail, password)
      // 성공하면 이 화면은 곧 사라진다 (PublicOnly가 페이지를 옮김)
    } catch (error) {
      setServerError(getErrorMessage(error))
      setSubmitting(false)
    }
  }

  return (
    <AuthCard title="로그인">
      {notice && (
        <div className="mb-4 rounded border border-blue-200 dark:border-blue-400/30 bg-blue-50 dark:bg-blue-400/10 px-3 py-2 text-sm text-blue-700 dark:text-blue-300">{notice}</div>
      )}
      <ErrorAlert message={serverError} />
      <form onSubmit={handleSubmit} noValidate>
        <FormField
          id="email"
          label="이메일"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          error={fieldErrors.email}
        />
        <FormField
          id="password"
          label="비밀번호"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          error={fieldErrors.password}
        />
        <SubmitButton loading={submitting} loadingText="로그인 중…">
          로그인
        </SubmitButton>
      </form>
      <p className="mt-4 text-center text-sm text-fg-soft">
        계정이 없나요?{' '}
        {/* 원래 가려던 주소(state.from)를 회원가입 화면에도 넘겨서, 가입 후에도 그리로 가게 한다 */}
        <Link to="/signup" state={location.state?.from ? { from: location.state.from } : undefined}
          className="text-blue-600 dark:text-blue-400 hover:underline">
          회원가입
        </Link>
      </p>
    </AuthCard>
  )
}
