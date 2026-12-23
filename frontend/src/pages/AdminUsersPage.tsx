import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../auth/authState'
import type { Role, User } from '../auth/types'
import { AppLayout } from '../components/AppLayout'
import { Field } from '../components/Field'

const ROLES: { value: Role; label: string; description: string }[] = [
  { value: 'OFFICER', label: 'Officer', description: 'Logs incidents and sees their own reports' },
  { value: 'SUPERVISOR', label: 'Supervisor', description: "Reviews their officers' reports first, sees all reports" },
  { value: 'ADMIN', label: 'Admin', description: 'Manages accounts and gives the final review' },
]

interface NewUserForm {
  username: string
  fullName: string
  email: string
  password: string
  role: Role
  supervisorId: string
}

const EMPTY_FORM: NewUserForm = { username: '', fullName: '', email: '', password: '', role: 'OFFICER', supervisorId: '' }

/** Quick checks in the browser so obvious mistakes show instantly. The backend checks the same rules. */
function validate(form: NewUserForm): Record<string, string> {
  const errors: Record<string, string> = {}
  const username = form.username.trim()
  if (username.length < 3 || username.length > 50) errors.username = 'Must be 3–50 characters'
  if (!form.fullName.trim()) errors.fullName = 'Required'
  if (!/^\S+@\S+\.\S+$/.test(form.email.trim())) errors.email = 'Enter a valid email address'
  if (form.password.length < 8) errors.password = 'Must be at least 8 characters'
  return errors
}

/** ADMIN only (locked in App.tsx and by the backend): create accounts, see them, and link officers to supervisors. */
export function AdminUsersPage() {
  const { user: me } = useAuth()
  const [form, setForm] = useState<NewUserForm>(EMPTY_FORM)
  const [showPassword, setShowPassword] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const [users, setUsers] = useState<User[]>([])
  const [usersError, setUsersError] = useState<string | null>(null)
  const [usersLoading, setUsersLoading] = useState(true)
  const [savingUserId, setSavingUserId] = useState<number | null>(null)
  const [rowMessage, setRowMessage] = useState<{ userId: number; text: string; isError: boolean } | null>(null)

  // Bumping this number re-runs the effect below, i.e. reloads the list
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    let cancelled = false
    api
      .get<User[]>('/users')
      .then((response) => {
        if (cancelled) return
        setUsers(response.data)
        setUsersError(null)
      })
      .catch((err) => {
        if (!cancelled) setUsersError(errorMessage(err, 'Could not load users'))
      })
      .finally(() => {
        if (!cancelled) setUsersLoading(false)
      })
    return () => {
      cancelled = true // ignore a late response if the page was left
    }
  }, [reloadKey])

  const supervisors = useMemo(() => users.filter((u) => u.role === 'SUPERVISOR' && u.active), [users])
  const officersWithoutSupervisor = users.filter((u) => u.role === 'OFFICER' && !u.supervisor).length

  function update<K extends keyof NewUserForm>(field: K, value: NewUserForm[K]) {
    setForm((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: '' }))
    setSuccess(null)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)
    setSuccess(null)

    const clientErrors = validate(form)
    setErrors(clientErrors)
    if (Object.keys(clientErrors).length > 0) return

    setSubmitting(true)
    try {
      const response = await api.post<User>('/auth/register', {
        username: form.username.trim(),
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        password: form.password,
        role: form.role,
        supervisorId: form.role === 'OFFICER' && form.supervisorId ? Number(form.supervisorId) : null,
      })
      const created = response.data
      setSuccess(
        `Account created for ${created.fullName} (${created.username}, ${created.role})` +
          (created.supervisor ? `, reporting to ${created.supervisor.fullName}.` : '.'),
      )
      setForm(EMPTY_FORM)
      setShowPassword(false)
      setReloadKey((key) => key + 1)
    } catch (err) {
      setErrors(fieldErrors(err))
      setFormError(errorMessage(err, 'Could not create the account'))
    } finally {
      setSubmitting(false)
    }
  }

  /** Runs one change to a row and shows the result (or the server's reason for refusing) under it. */
  async function updateRow(target: User, request: () => Promise<{ data: User } | void>, okText: (u: User) => string) {
    setSavingUserId(target.id)
    setRowMessage(null)
    try {
      const response = await request()
      const updated = response ? response.data : target
      if (response) setUsers((current) => current.map((u) => (u.id === target.id ? response.data : u)))
      setRowMessage({ userId: target.id, text: okText(updated), isError: false })
    } catch (err) {
      setRowMessage({ userId: target.id, text: errorMessage(err, 'Could not save the change'), isError: true })
    } finally {
      setSavingUserId(null)
    }
  }

  const changeSupervisor = (officer: User, supervisorId: string) =>
    updateRow(
      officer,
      () => api.put<User>(`/users/${officer.id}/supervisor`, { supervisorId: supervisorId ? Number(supervisorId) : null }),
      (u) => (u.supervisor ? `Now reports to ${u.supervisor.fullName}` : 'Supervisor removed'),
    )

  const changeRole = (target: User, role: Role) =>
    updateRow(target, () => api.put<User>(`/users/${target.id}/role`, { role }), (u) => `Role changed to ${u.role}`)

  const setActive = (target: User, active: boolean) =>
    updateRow(
      target,
      () => api.put<User>(`/users/${target.id}/active`, { active }),
      (u) => (u.active ? 'Account enabled' : 'Account disabled'),
    )

  const sendReset = (target: User) =>
    updateRow(
      target,
      async () => {
        await api.post(`/users/${target.id}/password-reset`)
      },
      (u) => `Reset link sent to ${u.email}`,
    )

  const selectedRole = ROLES.find((r) => r.value === form.role)

  return (
    <AppLayout>
      <div className="page-header">
        <h1>Manage users</h1>
        <p className="muted">Create accounts and assign each officer to the supervisor who reviews their reports.</p>
      </div>

      <div className="admin-grid">
        <section className="card">
          <h2>Create an account</h2>
          <form className="stack-form" onSubmit={handleSubmit} noValidate>
            <Field id="username" label="Username" error={errors.username}>
              <input
                id="username"
                autoComplete="off"
                value={form.username}
                onChange={(e) => update('username', e.target.value)}
                aria-invalid={Boolean(errors.username)}
              />
            </Field>

            <Field id="fullName" label="Full name" error={errors.fullName}>
              <input
                id="fullName"
                autoComplete="off"
                value={form.fullName}
                onChange={(e) => update('fullName', e.target.value)}
                aria-invalid={Boolean(errors.fullName)}
              />
            </Field>

            <Field id="email" label="Email" error={errors.email}>
              <input
                id="email"
                type="email"
                autoComplete="off"
                value={form.email}
                onChange={(e) => update('email', e.target.value)}
                aria-invalid={Boolean(errors.email)}
              />
            </Field>

            <Field id="password" label="Temporary password" error={errors.password} hint="At least 8 characters">
              <div className="password-field">
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="new-password"
                  value={form.password}
                  onChange={(e) => update('password', e.target.value)}
                  aria-invalid={Boolean(errors.password)}
                />
                <button
                  type="button"
                  className="toggle-password"
                  onClick={() => setShowPassword((shown) => !shown)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  aria-pressed={showPassword}
                  aria-controls="password"
                >
                  {showPassword ? 'Hide' : 'Show'}
                </button>
              </div>
            </Field>

            <Field id="role" label="Role" error={errors.role} hint={selectedRole?.description}>
              <select id="role" value={form.role} onChange={(e) => update('role', e.target.value as Role)}>
                {ROLES.map((role) => (
                  <option key={role.value} value={role.value}>
                    {role.label}
                  </option>
                ))}
              </select>
            </Field>

            {form.role === 'OFFICER' && (
              <Field
                id="supervisorId"
                label="Supervisor"
                error={errors.supervisorId}
                hint={
                  supervisors.length === 0
                    ? 'Create a supervisor account first'
                    : "Officers can't submit reports until they have a supervisor"
                }
              >
                <select
                  id="supervisorId"
                  value={form.supervisorId}
                  onChange={(e) => update('supervisorId', e.target.value)}
                  aria-invalid={Boolean(errors.supervisorId)}
                >
                  <option value="">None yet</option>
                  {supervisors.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.fullName}
                    </option>
                  ))}
                </select>
              </Field>
            )}

            {formError && (
              <p className="error" role="alert">
                {formError}
              </p>
            )}
            {success && (
              <p className="success" role="status">
                {success}
              </p>
            )}

            <button type="submit" disabled={submitting}>
              {submitting ? 'Creating…' : 'Create account'}
            </button>
          </form>
        </section>

        <section className="card">
          <h2>Accounts {usersLoading ? '' : `(${users.length})`}</h2>
          {officersWithoutSupervisor > 0 && (
            <p className="warning">
              {officersWithoutSupervisor === 1 ? '1 officer has' : `${officersWithoutSupervisor} officers have`} no
              supervisor and can't submit reports yet.
            </p>
          )}
          {usersError && (
            <p className="error" role="alert">
              {usersError}
            </p>
          )}
          {usersLoading ? (
            <p className="muted">Loading…</p>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Role</th>
                    <th>Supervisor</th>
                    <th>Account</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((u) => {
                    const isMe = u.id === me?.id
                    const busy = savingUserId === u.id
                    return (
                      <tr key={u.id} className={u.active ? undefined : 'row-disabled'}>
                        <td>
                          {u.fullName}
                          {isMe && <span className="muted"> (you)</span>}
                          <div className="muted small">
                            {u.username} · {u.email}
                          </div>
                          {rowMessage?.userId === u.id && (
                            <div className={rowMessage.isError ? 'field-error' : 'field-hint'} role="status">
                              {rowMessage.text}
                            </div>
                          )}
                        </td>
                        <td>
                          <select
                            className="compact"
                            aria-label={`Role for ${u.fullName}`}
                            value={u.role}
                            disabled={busy || isMe}
                            title={isMe ? "You can't change your own role" : undefined}
                            onChange={(e) => changeRole(u, e.target.value as Role)}
                          >
                            {ROLES.map((r) => (
                              <option key={r.value} value={r.value}>
                                {r.label}
                              </option>
                            ))}
                          </select>
                        </td>
                        <td>
                          {u.role === 'OFFICER' ? (
                            <select
                              className="compact"
                              aria-label={`Supervisor for ${u.fullName}`}
                              value={u.supervisor?.id ?? ''}
                              disabled={busy}
                              onChange={(e) => changeSupervisor(u, e.target.value)}
                            >
                              <option value="">None</option>
                              {supervisors.map((s) => (
                                <option key={s.id} value={s.id}>
                                  {s.fullName}
                                </option>
                              ))}
                            </select>
                          ) : (
                            <span className="muted">—</span>
                          )}
                        </td>
                        <td>
                          <div className="row-actions">
                            <span className={u.active ? 'badge reviewed' : 'badge'}>{u.active ? 'Active' : 'Disabled'}</span>
                            {!isMe && (
                              <button className="link-button" disabled={busy} onClick={() => setActive(u, !u.active)}>
                                {u.active ? 'Disable' : 'Enable'}
                              </button>
                            )}
                            {u.active && (
                              <button className="link-button" disabled={busy} onClick={() => sendReset(u)}>
                                Send reset link
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </AppLayout>
  )
}
