import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'

import { getErrorMessage } from '../api/client.js'
import AuthCard from '../components/AuthCard.jsx'
import ErrorAlert from '../components/ErrorAlert.jsx'
import FormField from '../components/FormField.jsx'
import SubmitButton from '../components/SubmitButton.jsx'
import { useAuth } from '../hooks/useAuth.jsx'

const EMAIL_PATTERN = /^\S+@\S+$/
// 서버(SignupRequest)와 같은 규칙. 길이는 자바와 같은 방식(UTF-16 글자 수)으로 센다
const EMAIL_MAX = 100
const PASSWORD_MIN = 8
const PASSWORD_MAX = 64
const PASSWORD_MAX_BYTES = 72
const NICKNAME_MIN = 2
const NICKNAME_MAX = 20

/** UTF-8로 몇 바이트인지 (한글은 1자에 3바이트). BCrypt는 72바이트까지만 처리한다 (명세 §8.1) */
function utf8Bytes(text) {
  return new TextEncoder().encode(text).length
}

/**
 * 회원가입 (명세 §9.3 /signup, §8.1).
 * - 서버와 같은 규칙을 화면에서도 미리 검사해 바로 알려 준다. 최종 검사는 서버가 한다.
 *   특히 72바이트 규칙은 서버 메시지에 필드 이름(passwordWithin72Bytes)이 붙어 나와서 화면에서 먼저 막는다.
 * - "비밀번호 확인" 칸이 다르면 서버에 보내지 않는다 (오타로 가입했다가 로그인을 못 하는 일 방지).
 * - 가입에 성공하면 바로 로그인하고(useAuth.signup), PublicOnly가 내 리그 목록(또는 원래 가려던 주소)으로 옮긴다.
 */
export default function SignupPage() {
  const { signup } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()

  const [form, setForm] = useState({ email: '', password: '', passwordConfirm: '', nickname: '' })
  const [fieldErrors, setFieldErrors] = useState({})
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const change = (field) => (event) => setForm((prev) => ({ ...prev, [field]: event.target.value }))

  const validate = ({ email, password, passwordConfirm, nickname }) => {
    const errors = {}
    if (!email) {
      errors.email = '이메일을 입력해 주세요.'
    } else if (!EMAIL_PATTERN.test(email)) {
      errors.email = '올바른 이메일 형식이 아닙니다.'
    } else if (email.length > EMAIL_MAX) {
      errors.email = `이메일은 ${EMAIL_MAX}자 이하여야 합니다.`
    }

    if (!password) {
      errors.password = '비밀번호를 입력해 주세요.'
    } else if (password.length < PASSWORD_MIN || password.length > PASSWORD_MAX) {
      errors.password = `비밀번호는 ${PASSWORD_MIN}~${PASSWORD_MAX}자여야 합니다.`
    } else if (utf8Bytes(password) > PASSWORD_MAX_BYTES) {
      errors.password = '비밀번호가 너무 깁니다. 한글은 1자에 3바이트로 세어 72바이트 이하여야 합니다.'
    }

    if (!passwordConfirm) {
      errors.passwordConfirm = '비밀번호를 한 번 더 입력해 주세요.'
    } else if (password !== passwordConfirm) {
      errors.passwordConfirm = '비밀번호가 서로 다릅니다.'
    }

    if (!nickname) {
      errors.nickname = '닉네임을 입력해 주세요.'
    } else if (nickname.length < NICKNAME_MIN || nickname.length > NICKNAME_MAX) {
      errors.nickname = `닉네임은 ${NICKNAME_MIN}~${NICKNAME_MAX}자여야 합니다.`
    }
    return errors
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submitting) {
      return
    }
    // 이메일·닉네임 앞뒤 공백은 지운다. 비밀번호는 그대로
    const values = { ...form, email: form.email.trim(), nickname: form.nickname.trim() }
    const errors = validate(values)
    setFieldErrors(errors)
    setServerError('')
    if (Object.keys(errors).length > 0) {
      return
    }

    setSubmitting(true)
    try {
      await signup(values.email, values.password, values.nickname)
      // 성공하면 이 화면은 곧 사라진다 (PublicOnly가 페이지를 옮김)
    } catch (error) {
      if (error.signedUp) {
        // 가입은 됐는데 자동 로그인만 실패한 경우: 로그인 화면에서 다시 시도하게 한다
        navigate('/login', {
          replace: true,
          state: { ...location.state, email: values.email, notice: '가입이 완료됐습니다. 로그인해 주세요.' },
        })
        return
      }
      setServerError(getErrorMessage(error))
      setSubmitting(false)
    }
  }

  return (
    <AuthCard title="회원가입">
      <ErrorAlert message={serverError} />
      <form onSubmit={handleSubmit} noValidate>
        <FormField id="email" label="이메일" type="email" autoComplete="email"
          value={form.email} onChange={change('email')} error={fieldErrors.email} />
        <FormField id="password" label="비밀번호 (8~64자)" type="password" autoComplete="new-password"
          value={form.password} onChange={change('password')} error={fieldErrors.password} />
        <FormField id="passwordConfirm" label="비밀번호 확인" type="password" autoComplete="new-password"
          value={form.passwordConfirm} onChange={change('passwordConfirm')} error={fieldErrors.passwordConfirm} />
        <FormField id="nickname" label="닉네임 (2~20자)" type="text" autoComplete="nickname"
          value={form.nickname} onChange={change('nickname')} error={fieldErrors.nickname} />
        <SubmitButton loading={submitting} loadingText="가입 중…">
          가입하기
        </SubmitButton>
      </form>
      <p className="mt-4 text-center text-sm text-fg-soft">
        이미 계정이 있나요?{' '}
        <Link to="/login" state={location.state?.from ? { from: location.state.from } : undefined}
          className="text-blue-600 dark:text-blue-400 hover:underline">
          로그인
        </Link>
      </p>
    </AuthCard>
  )
}
