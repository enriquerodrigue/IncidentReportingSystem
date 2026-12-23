import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../auth/authState'
import { AppLayout } from '../components/AppLayout'
import { ActivityFeed } from '../incidents/ActivityFeed'
import { ReviewBadge } from '../incidents/ReviewBadge'
import { ReviewPanel } from '../incidents/ReviewPanel'
import { SeverityBadge } from '../incidents/SeverityBadge'
import { CAN_SEE_ALL_REPORTS, formatDateTime, STATUS_LABELS, type IncidentDetail } from '../incidents/types'
import { WorkPanel } from '../incidents/WorkPanel'

/**
 * One report: its content, the work on it (status and assignee), its review, and the activity timeline.
 * The backend only returns it to its author, its assignee, supervisors and admins
 * (anyone else gets "Report not found").
 */
export function ReportDetailPage() {
  const { id } = useParams()
  const { user } = useAuth()
  const [report, setReport] = useState<IncidentDetail | null>(null)
  const [error, setError] = useState<string | null>(null)
  // bumped after every change so the timeline reloads and shows the new event
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let cancelled = false
    api
      .get<IncidentDetail>(`/incidents/${id}`)
      .then((response) => {
        if (!cancelled) setReport(response.data)
      })
      .catch((err) => {
        if (!cancelled) setError(errorMessage(err, 'Could not load this report'))
      })
    return () => {
      cancelled = true
    }
  }, [id])

  function changed(next: IncidentDetail) {
    setReport(next)
    setVersion((v) => v + 1)
  }

  const canSeeAll = user != null && (CAN_SEE_ALL_REPORTS as readonly string[]).includes(user.role)
  const backTo = canSeeAll ? { to: '/reports', label: 'All reports' } : { to: '/my-reports', label: 'My reports' }

  return (
    <AppLayout>
      <p className="back-link">
        <Link to={backTo.to}>← {backTo.label}</Link>
      </p>

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!report && !error && <p className="muted">Loading…</p>}

      {report && (
        <div className="report-layout">
          <article className="card report-detail">
            <header className="report-header">
              <div>
                <p className="mono muted">{report.reference}</p>
                <h1>{report.title}</h1>
              </div>
              <div className="report-badges">
                <SeverityBadge severity={report.severity} />
                <span className="badge">{STATUS_LABELS[report.status]}</span>
                <ReviewBadge stage={report.reviewStage} />
              </div>
            </header>

            <dl className="details">
              <dt>Type</dt>
              <dd>{report.type}</dd>
              <dt>Location</dt>
              <dd>
                {report.location}
                {report.building && ` · ${report.building}`}
                {report.floor && `, floor ${report.floor}`}
              </dd>
              <dt>Occurred</dt>
              <dd>{formatDateTime(report.occurredAt)}</dd>
              <dt>Reported</dt>
              <dd>{formatDateTime(report.reportedAt)}</dd>
              <dt>Reported by</dt>
              <dd>
                {report.reportedBy.fullName} <span className="muted">({report.reportedBy.username})</span> ·{' '}
                <a href={`mailto:${report.reporterEmail}`}>{report.reporterEmail}</a>
              </dd>
            </dl>

            <h2 className="section-title">What happened</h2>
            <p className="report-body">{report.description}</p>

            <ActivityFeed incidentId={report.id} version={version} />
          </article>

          <aside className="report-side">
            <div className="card">
              <WorkPanel report={report} onChange={changed} />
            </div>
            <div className="card">
              <ReviewPanel report={report} onChange={changed} />
            </div>
          </aside>
        </div>
      )}
    </AppLayout>
  )
}
