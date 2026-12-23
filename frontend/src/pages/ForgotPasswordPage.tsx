import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { AuthCard } from '../components/AuthCard'

/** Step 1 of resetting a password: ask for the account's email and have the backend send a link. */
export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [sentTo, setSentTo] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    const trimmed = email.trim()
    if (!/^\S+@\S+\.\S+$/.test(trimmed)) {
      setError('Enter a valid email address')
      return
    }
    setError(null)
    setSubmitting(true)
    try {
      await api.post('/auth/forgot-password', { email: trimmed })
      setSentTo(trimmed)
    } catch (err) {
      setError(errorMessage(err, 'Could not send the reset email'))
    } finally {
      setSubmitting(false)
    }
  }

  if (sentTo) {
    return (
      <AuthCard subtitle="Check your email">
        <p className="success" role="status">
          If an account exists for <strong>{sentTo}</strong>, we've sent a link to reset its password. The link
          expires in 30 minutes.
        </p>
        {import.meta.env.DEV && (
          <p className="field-hint dev-hint">
            Development: open the Mailpit inbox at <a href="http://localhost:8025" target="_blank" rel="noreferrer">localhost:8025</a>
          </p>
        )}
        <p className="auth-links">
          <Link to="/login">Back to sign in</Link>
        </p>
      </AuthCard>
    )
  }

  return (
    <AuthCard subtitle="Reset your password" onSubmit={handleSubmit}>
      <p className="muted intro">Enter the email address on your account and we'll send you a link to choose a new password.</p>

      <label htmlFor="email">Email</label>
      <input
        id="email"
        type="email"
        autoComplete="email"
        autoFocus
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        aria-invalid={Boolean(error)}
      />

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <button type="submit" disabled={submitting || !email}>
        {submitting ? 'Sending…' : 'Send reset link'}
      </button>

      <p className="auth-links">
        <Link to="/login">Back to sign in</Link>
      </p>
    </AuthCard>
  )
}
