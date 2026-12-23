import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../auth/authState'
import type { User } from '../auth/types'
import { AppLayout } from '../components/AppLayout'
import { Field } from '../components/Field'
import { PasswordInput } from '../components/PasswordInput'

/**
 * Your account: details and changing your password.
 * Accounts an admin just created land here first and must replace their temporary password.
 */
export function AccountPage() {
  const { user, updateUser } = useAuth()
  const navigate = useNavigate()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [success, setSuccess] = useState(false)
  const [saving, setSaving] = useState(false)

  if (!user) return null
  const firstLogin = Boolean(user.mustChangePassword)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)
    setSuccess(false)
    const clientErrors: Record<string, string> = {}
    if (!current) clientErrors.currentPassword = 'Enter your current password'
    if (next.length < 8) clientErrors.newPassword = 'Must be at least 8 characters'
    else if (next !== confirm) clientErrors.confirm = "Passwords don't match"
    setErrors(clientErrors)
    if (Object.keys(clientErrors).length > 0) return

    setSaving(true)
    try {
      const response = await api.post<User>('/auth/change-password', { currentPassword: current, newPassword: next })
      updateUser(response.data)
      setCurrent('')
      setNext('')
      setConfirm('')
      if (firstLogin) {
        navigate('/', { replace: true })
      } else {
        setSuccess(true)
      }
    } catch (err) {
      const fields = fieldErrors(err)
      setErrors(fields)
      if (Object.keys(fields).length === 0) setFormError(errorMessage(err, 'Could not change your password'))
    } finally {
      setSaving(false)
    }
  }

  const form = (
    <form className="stack-form" onSubmit={handleSubmit} noValidate>
      <Field id="current-password" label={firstLogin ? 'Temporary password' : 'Current password'} error={errors.currentPassword}>
        <PasswordInput id="current-password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
      </Field>
      <Field id="new-password" label="New password" error={errors.newPassword} hint="At least 8 characters">
        <PasswordInput id="new-password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
      </Field>
      <Field id="confirm-password" label="Confirm new password" error={errors.confirm}>
        <PasswordInput id="confirm-password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
      </Field>
      {formError && (
        <p className="error" role="alert">
          {formError}
        </p>
      )}
      {success && (
        <p className="success" role="status">
          Your password has been changed.
        </p>
      )}
      <div className="actions">
        <button type="submit" disabled={saving}>
          {saving ? 'Saving…' : firstLogin ? 'Set my password' : 'Change password'}
        </button>
      </div>
    </form>
  )

  if (firstLogin) {
    return (
      <AppLayout minimal>
        <section className="card narrow-page">
          <h1>Choose your password</h1>
          <p className="muted">
            Welcome, {user.fullName.split(' ')[0]}. Your account was set up with a temporary password. Choose your own to
            continue.
          </p>
          {form}
        </section>
      </AppLayout>
    )
  }

  return (
    <AppLayout>
      <div className="page-header">
        <h1>Your account</h1>
      </div>
      <div className="admin-grid">
        <section className="card">
          <h2>Details</h2>
          <dl className="details">
            <dt>Name</dt>
            <dd>{user.fullName}</dd>
            <dt>Username</dt>
            <dd>{user.username}</dd>
            <dt>Email</dt>
            <dd>{user.email}</dd>
            <dt>Role</dt>
            <dd>{user.role}</dd>
            {user.role === 'OFFICER' && (
              <>
                <dt>Supervisor</dt>
                <dd>{user.supervisor ? user.supervisor.fullName : <span className="muted">Not assigned yet</span>}</dd>
              </>
            )}
          </dl>
          <p className="muted small">To change these details, ask an admin.</p>
        </section>
        <section className="card">
          <h2>Change password</h2>
          {form}
        </section>
      </div>
    </AppLayout>
  )
}
