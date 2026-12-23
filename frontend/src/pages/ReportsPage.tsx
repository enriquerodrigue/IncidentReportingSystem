import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../auth/authState'
import { AppLayout } from '../components/AppLayout'
import { ReportFiltersBar } from '../incidents/ReportFiltersBar'
import { ReviewBadge } from '../incidents/ReviewBadge'
import { SeverityBadge } from '../incidents/SeverityBadge'
import {
  formatDateTime,
  STATUS_LABELS,
  type IncidentSummary,
  type Page,
  type ReportFilters,
  type ReviewFilter,
} from '../incidents/types'

const PAGE_SIZE = 20
const FILTER_KEYS = ['status', 'severity', 'typeId', 'locationId', 'from', 'to', 'q'] as const

/** Review tabs differ by role: each sees "their" queue first. */
const REVIEW_TABS: Record<'SUPERVISOR' | 'ADMIN', { value: ReviewFilter; label: string }[]> = {
  SUPERVISOR: [
    { value: 'ALL', label: 'All' },
    { value: 'MY_QUEUE', label: 'Waiting for me' },
    { value: 'AWAITING_ADMIN', label: 'Awaiting admin' },
    { value: 'REVIEWED', label: 'Reviewed' },
  ],
  ADMIN: [
    { value: 'ALL', label: 'All' },
    { value: 'AWAITING_ADMIN', label: 'Ready for admin' },
    { value: 'AWAITING_SUPERVISOR', label: 'Awaiting supervisor' },
    { value: 'REVIEWED', label: 'Reviewed' },
  ],
}

const EMPTY: Record<ReviewFilter, string> = {
  ALL: 'No reports have been submitted yet.',
  MY_QUEUE: "Nothing waiting for you. Your officers' reports will appear here.",
  AWAITING_SUPERVISOR: 'No reports are waiting for a supervisor.',
  AWAITING_ADMIN: 'Nothing waiting for an admin review.',
  REVIEWED: 'No reports have been fully reviewed yet.',
}

/**
 * scope="all":  every report (supervisors and admins, locked in App.tsx and by the backend)
 * scope="mine": the user's own reports, with a second view for reports assigned to them
 * Filters live in the address bar, so a filtered list can be bookmarked or shared.
 */
export function ReportsPage({ scope }: { scope: 'all' | 'mine' }) {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()

  const reviewTabs = user?.role === 'ADMIN' ? REVIEW_TABS.ADMIN : REVIEW_TABS.SUPERVISOR
  const review: ReviewFilter =
    scope === 'all' ? (reviewTabs.find((t) => t.value === params.get('review'))?.value ?? 'ALL') : 'ALL'
  const view: 'mine' | 'assigned' = scope === 'mine' && params.get('view') === 'assigned' ? 'assigned' : 'mine'
  const page = Math.max(0, Number(params.get('page') ?? 0) || 0)
  const filters: ReportFilters = { review }
  for (const key of FILTER_KEYS) {
    const value = params.get(key)
    if (value) (filters as Record<string, string>)[key] = value
  }
  const filterKey = params.toString()

  const [data, setData] = useState<Page<IncidentSummary> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    const url = scope === 'all' ? '/incidents' : view === 'assigned' ? '/incidents/assigned' : '/incidents/mine'
    const query: Record<string, string | number> = { page, size: PAGE_SIZE }
    for (const [key, value] of new URLSearchParams(filterKey)) {
      if (key !== 'page' && key !== 'view') query[key] = value
    }
    if (scope === 'all') query.review = review
    api
      .get<Page<IncidentSummary>>(url, { params: query })
      .then((response) => {
        if (!cancelled) {
          setData(response.data)
          setError(null)
        }
      })
      .catch((err) => {
        if (!cancelled) setError(errorMessage(err, 'Could not load reports'))
      })
    return () => {
      cancelled = true
    }
  }, [scope, view, page, review, filterKey])

  /** Writes filters/tabs back to the address bar; any change goes back to page 1. */
  function update(next: { filters?: ReportFilters; review?: ReviewFilter; view?: 'mine' | 'assigned'; page?: number }) {
    const f = next.filters ?? filters
    const query: Record<string, string> = {}
    const nextReview = next.review ?? f.review ?? review
    if (scope === 'all' && nextReview !== 'ALL') query.review = nextReview
    const nextView = next.view ?? view
    if (scope === 'mine' && nextView === 'assigned') query.view = 'assigned'
    for (const key of FILTER_KEYS) {
      const value = f[key]
      if (value) query[key] = String(value)
    }
    if (next.page && next.page > 0) query.page = String(next.page)
    setParams(query)
  }

  const mine = scope === 'mine'
  const filtered = FILTER_KEYS.some((key) => filters[key])
  const emptyMessage = filtered
    ? 'No reports match these filters.'
    : mine
      ? view === 'assigned'
        ? 'Nothing is assigned to you.'
        : "You haven't submitted any reports yet."
      : EMPTY[review]

  return (
    <AppLayout>
      <div className="page-header page-header-row">
        <div>
          <h1>{mine ? 'My reports' : 'All reports'}</h1>
          <p className="muted">
            {mine
              ? 'Reports you have written, and reports assigned to you to follow up.'
              : user?.role === 'ADMIN'
                ? "Every submitted report, newest first. Officers' reports go to their supervisor first, but you can review any report at any time."
                : "Every submitted report, newest first. You review your own officers' reports before an admin does."}
          </p>
        </div>
        <Link to="/report" className="button-link">
          Report an incident
        </Link>
      </div>

      <section className="card">
        <div className="tabs" role="tablist" aria-label={mine ? 'Which reports' : 'Filter by review'}>
          {mine
            ? (
                [
                  ['mine', 'Written by me'],
                  ['assigned', 'Assigned to me'],
                ] as const
              ).map(([value, label]) => (
                <button
                  key={value}
                  role="tab"
                  aria-selected={view === value}
                  className={view === value ? 'tab active' : 'tab'}
                  onClick={() => update({ view: value, page: 0 })}
                >
                  {label}
                </button>
              ))
            : reviewTabs.map((t) => (
                <button
                  key={t.value}
                  role="tab"
                  aria-selected={review === t.value}
                  className={review === t.value ? 'tab active' : 'tab'}
                  onClick={() => update({ review: t.value, page: 0 })}
                >
                  {t.label}
                </button>
              ))}
        </div>

        <ReportFiltersBar
          key={filterKey /* resets the search box when filters are cleared or changed elsewhere */}
          filters={filters}
          includeInactive={user?.role === 'ADMIN'}
          onChange={(next) => update({ filters: next, page: 0 })}
        />

        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {!data && !error && <p className="muted">Loading…</p>}
        {data && data.totalElements === 0 && <p className="muted empty">{emptyMessage}</p>}

        {data && data.totalElements > 0 && (
          <>
            <div className="table-wrap">
              <table className="table table-clickable">
                <thead>
                  <tr>
                    <th>Ref</th>
                    <th>Title</th>
                    <th>Type</th>
                    <th>Location</th>
                    <th>Severity</th>
                    <th>Occurred</th>
                    {!(mine && view === 'mine') && <th>Reported by</th>}
                    <th>Assigned to</th>
                    <th>Review</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((r) => (
                    <tr key={r.id} onClick={() => navigate(`/reports/${r.id}`)}>
                      <td className="mono">{r.reference}</td>
                      <td>
                        <Link to={`/reports/${r.id}`} onClick={(e) => e.stopPropagation()}>
                          {r.title}
                        </Link>
                        <div className="muted small">{STATUS_LABELS[r.status]}</div>
                      </td>
                      <td>{r.type}</td>
                      <td>{r.location}</td>
                      <td>
                        <SeverityBadge severity={r.severity} />
                      </td>
                      <td className="nowrap">{formatDateTime(r.occurredAt)}</td>
                      {!(mine && view === 'mine') && <td>{r.reportedBy.fullName}</td>}
                      <td>{r.assignedTo ? r.assignedTo.fullName : <span className="muted">—</span>}</td>
                      <td>
                        <ReviewBadge stage={r.reviewStage} />
                        {r.reviewStage === 'AWAITING_SUPERVISOR' && (
                          <div className="muted small">
                            {r.responsibleSupervisor ? r.responsibleSupervisor.fullName : 'No supervisor assigned'}
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="pager">
              <span className="muted">
                Page {data.page + 1} of {data.totalPages} · {data.totalElements} report{data.totalElements === 1 ? '' : 's'}
              </span>
              <div className="actions">
                <button className="secondary" disabled={data.page === 0} onClick={() => update({ page: data.page - 1 })}>
                  Previous
                </button>
                <button
                  className="secondary"
                  disabled={data.page + 1 >= data.totalPages}
                  onClick={() => update({ page: data.page + 1 })}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </section>
    </AppLayout>
  )
}
