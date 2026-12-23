import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage, fieldErrors } from '../api/client'
import { AuthCard } from '../components/AuthCard'
import { PasswordInput } from '../components/PasswordInput'

/** Step 2: the page the emailed link opens (/reset-password?token=...). Sets the new password. */
export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token')
  const navigate = useNavigate()

  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [linkInvalid, setLinkInvalid] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  if (!token || linkInvalid) {
    return (
      <AuthCard subtitle="Reset your password">
        <p className="error" role="alert">
          {error ?? 'This reset link is incomplete. Open the link from your email again, or request a new one.'}
        </p>
        <p className="auth-links">
          <Link to="/forgot-password">Request a new link</Link>
          <Link to="/login">Back to sign in</Link>
        </p>
      </AuthCard>
    )
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (password.length < 8) {
      setError('Password must be at least 8 characters')
      return
    }
    if (password !== confirm) {
      setError("Passwords don't match")
      return
    }
    setError(null)
    setSubmitting(true)
    try {
      await api.post('/auth/reset-password', { token, newPassword: password })
      navigate('/login', { replace: true, state: { passwordReset: true } })
    } catch (err) {
      const fields = fieldErrors(err)
      if (fields.newPassword) {
        setError(`Password ${fields.newPassword}`)
      } else {
        // 400 without field errors = invalid, used or expired link
        setError(errorMessage(err, 'Could not reset the password'))
        setLinkInvalid(true)
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthCard subtitle="Choose a new password" onSubmit={handleSubmit}>
      <label htmlFor="new-password">New password</label>
      <PasswordInput
        id="new-password"
        autoComplete="new-password"
        autoFocus
        value={password}
        onChange={(e) => setPassword(e.target.value)}
      />
      <span className="field-hint">At least 8 characters</span>

      <label htmlFor="confirm-password">Confirm new password</label>
      <PasswordInput
        id="confirm-password"
        autoComplete="new-password"
        value={confirm}
        onChange={(e) => setConfirm(e.target.value)}
      />

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <button type="submit" disabled={submitting || !password || !confirm}>
        {submitting ? 'Saving…' : 'Set new password'}
      </button>

      <p className="auth-links">
        <Link to="/login">Back to sign in</Link>
      </p>
    </AuthCard>
  )
}
