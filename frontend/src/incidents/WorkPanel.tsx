import { useEffect, useState } from 'react'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../auth/authState'
import { formatDateTime, STATUS_LABELS, type IncidentDetail, type IncidentStatus, type PersonRef } from './types'

/**
 * The work on a report, separate from review:
 *   Open → In progress → Resolved → Closed   (Reopen goes back to Open)
 *   start, resolve: the assignee, or any supervisor/admin
 *   close, reopen, assign: supervisors and admins
 */
export function WorkPanel({ report, onChange }: { report: IncidentDetail; onChange: (r: IncidentDetail) => void }) {
  const { user } = useAuth()
  const isManager = user?.role === 'SUPERVISOR' || user?.role === 'ADMIN'
  const isAssignee = user != null && report.assignedTo?.id === user.id
  const canWork = isManager || isAssignee

  const [assignable, setAssignable] = useState<PersonRef[]>([])
  const [resolving, setResolving] = useState(false)
  const [resolution, setResolution] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!isManager) return
    let cancelled = false
    api
      .get<PersonRef[]>('/users/assignable')
      .then((r) => {
        if (!cancelled) setAssignable(r.data)
      })
      .catch(() => {
        /* the dropdown just stays empty */
      })
    return () => {
      cancelled = true
    }
  }, [isManager])

  async function run(request: () => Promise<{ data: IncidentDetail }>) {
    setError(null)
    setSaving(true)
    try {
      const response = await request()
      onChange(response.data)
      return true
    } catch (err) {
      const fields = fieldErrors(err)
      setError(fields.resolution ?? fields.assigneeId ?? errorMessage(err, 'Could not save the change'))
      return false
    } finally {
      setSaving(false)
    }
  }

  const changeStatus = (status: IncidentStatus, notes?: string) =>
    run(() => api.post<IncidentDetail>(`/incidents/${report.id}/status`, { status, resolution: notes }))

  async function submitResolution() {
    if (!resolution.trim()) {
      setError('Describe how it was resolved')
      return
    }
    if (await changeStatus('RESOLVED', resolution)) {
      setResolving(false)
      setResolution('')
    }
  }

  const assigneeIsListed = report.assignedTo == null || assignable.some((p) => p.id === report.assignedTo!.id)

  return (
    <section className="panel">
      <h2 className="section-title">Work</h2>
      <dl className="details">
        <dt>Status</dt>
        <dd>
          <span className={`badge status-${report.status.toLowerCase()}`}>{STATUS_LABELS[report.status]}</span>
          {report.resolvedAt && <span className="muted small"> · resolved {formatDateTime(report.resolvedAt)}</span>}
        </dd>
        <dt>Assigned to</dt>
        <dd>
          {isManager ? (
            <select
              className="compact"
              aria-label="Assigned to"
              value={report.assignedTo?.id ?? ''}
              disabled={saving}
              onChange={(e) =>
                run(() =>
                  api.put<IncidentDetail>(`/incidents/${report.id}/assignee`, {
                    assigneeId: e.target.value ? Number(e.target.value) : null,
                  }),
                )
              }
            >
              <option value="">Nobody</option>
              {!assigneeIsListed && report.assignedTo && (
                <option value={report.assignedTo.id}>{report.assignedTo.fullName} (disabled)</option>
              )}
              {assignable.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.fullName}
                </option>
              ))}
            </select>
          ) : report.assignedTo ? (
            report.assignedTo.fullName + (isAssignee ? ' (you)' : '')
          ) : (
            <span className="muted">Nobody yet</span>
          )}
        </dd>
      </dl>

      {report.resolution && (
        <>
          <h3 className="sub-title">{report.status === 'OPEN' || report.status === 'IN_PROGRESS' ? 'Previous resolution' : 'Resolution'}</h3>
          <p className="report-body">{report.resolution}</p>
        </>
      )}

      {canWork && (
        <div className="work-actions">
          {resolving ? (
            <div className="resolve-form">
              <label htmlFor="resolution">How was it resolved?</label>
              <textarea
                id="resolution"
                rows={4}
                maxLength={5000}
                value={resolution}
                onChange={(e) => setResolution(e.target.value)}
                autoFocus
              />
              <div className="actions">
                <button disabled={saving} onClick={submitResolution}>
                  {saving ? 'Saving…' : 'Mark resolved'}
                </button>
                <button className="secondary" disabled={saving} onClick={() => setResolving(false)}>
                  Cancel
                </button>
              </div>
            </div>
          ) : (
            <div className="actions">
              {report.status === 'OPEN' && (
                <button className="secondary" disabled={saving} onClick={() => changeStatus('IN_PROGRESS')}>
                  Start work
                </button>
              )}
              {(report.status === 'OPEN' || report.status === 'IN_PROGRESS') && (
                <button disabled={saving} onClick={() => setResolving(true)}>
                  Resolve…
                </button>
              )}
              {isManager && report.status === 'RESOLVED' && (
                <button disabled={saving} onClick={() => changeStatus('CLOSED')}>
                  Close
                </button>
              )}
              {isManager && (report.status === 'RESOLVED' || report.status === 'CLOSED') && (
                <button className="secondary" disabled={saving} onClick={() => changeStatus('OPEN')}>
                  Reopen
                </button>
              )}
            </div>
          )}
        </div>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </section>
  )
}
