import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { errorMessage } from '../api/client'
import { useAuth } from '../auth/authState'
import { AuthCard } from '../components/AuthCard'
import { PasswordInput } from '../components/PasswordInput'

interface LoginLocationState {
  from?: string
  passwordReset?: boolean
}

export function LoginPage() {
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const state = (location.state as LoginLocationState | null) ?? {}
  const redirectTo = state.from ?? '/'

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  // Already logged in? Skip the form.
  if (user) {
    return <Navigate to={redirectTo} replace />
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(username.trim(), password)
      navigate(redirectTo, { replace: true })
    } catch (err) {
      setError(errorMessage(err, 'Login failed'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthCard subtitle="Sign in to continue" onSubmit={handleSubmit}>
      {state.passwordReset && !error && (
        <p className="success" role="status">
          Your password has been changed. Sign in with your new password.
        </p>
      )}

      <label htmlFor="username">Username</label>
      <input
        id="username"
        autoComplete="username"
        autoFocus
        value={username}
        onChange={(e) => setUsername(e.target.value)}
        required
      />

      <div className="label-row">
        <label htmlFor="password">Password</label>
        <Link to="/forgot-password" className="small-link">
          Forgot password?
        </Link>
      </div>
      <PasswordInput
        id="password"
        autoComplete="current-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        required
      />

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <button type="submit" disabled={submitting || !username || !password}>
        {submitting ? 'Signing in…' : 'Sign in'}
      </button>
    </AuthCard>
  )
}
