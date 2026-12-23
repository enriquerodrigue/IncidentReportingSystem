import { useEffect, useState, type FormEvent } from 'react'
import { api, errorMessage } from '../api/client'
import { formatDateTime, STATUS_LABELS, type ActivityItem, type IncidentStatus } from './types'

/** What an event says on the timeline, e.g. "assigned it to Oscar Officer". */
function describe(item: ActivityItem): string {
  switch (item.type) {
    case 'SUBMITTED':
      return 'submitted the report'
    case 'SUPERVISOR_REVIEWED':
      return 'reviewed it as supervisor'
    case 'SUPERVISOR_REVIEW_UNDONE':
      return 'undid their supervisor review'
    case 'ADMIN_REVIEWED':
      return 'gave the admin review'
    case 'ADMIN_REVIEW_UNDONE':
      return 'undid the admin review'
    case 'ASSIGNED':
      return `assigned it to ${item.detail}`
    case 'UNASSIGNED':
      return 'removed the assignee'
    case 'STATUS_CHANGED':
      return item.detail === 'OPEN'
        ? 'reopened it'
        : `changed the status to ${STATUS_LABELS[item.detail as IncidentStatus] ?? item.detail}`
    default:
      return 'updated the report'
  }
}

/**
 * The report's timeline (events and comments, oldest first) with a box to add a comment.
 * `version` is bumped by the page whenever the report changes, so new events show up.
 */
export function ActivityFeed({ incidentId, version }: { incidentId: number; version: number }) {
  const [items, setItems] = useState<ActivityItem[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [body, setBody] = useState('')
  const [posting, setPosting] = useState(false)
  const [postError, setPostError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    api
      .get<ActivityItem[]>(`/incidents/${incidentId}/activity`)
      .then((r) => {
        if (!cancelled) setItems(r.data)
      })
      .catch((err) => {
        if (!cancelled) setError(errorMessage(err, 'Could not load the activity'))
      })
    return () => {
      cancelled = true
    }
  }, [incidentId, version])

  async function addComment(event: FormEvent) {
    event.preventDefault()
    if (!body.trim()) return
    setPosting(true)
    setPostError(null)
    try {
      const response = await api.post<ActivityItem>(`/incidents/${incidentId}/comments`, { body: body.trim() })
      setItems((current) => [...(current ?? []), response.data])
      setBody('')
    } catch (err) {
      setPostError(errorMessage(err, 'Could not add the comment'))
    } finally {
      setPosting(false)
    }
  }

  return (
    <section className="panel">
      <h2 className="section-title">Activity</h2>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!items && !error && <p className="muted">Loading…</p>}
      {items && (
        <ol className="activity">
          {items.map((item) =>
            item.kind === 'COMMENT' ? (
              <li key={item.key} className="activity-comment">
                <div className="activity-meta">
                  <strong>{item.actor.fullName}</strong> <span className="muted">commented · {formatDateTime(item.createdAt)}</span>
                </div>
                <p className="comment-body">{item.body}</p>
              </li>
            ) : (
              <li key={item.key} className="activity-event">
                <span className="activity-dot" aria-hidden="true" />
                <span>
                  <strong>{item.actor.fullName}</strong> {describe(item)}{' '}
                  <span className="muted">· {formatDateTime(item.createdAt)}</span>
                </span>
              </li>
            ),
          )}
        </ol>
      )}

      <form className="comment-form" onSubmit={addComment}>
        <label htmlFor="comment" className="visually-hidden">
          Add a comment
        </label>
        <textarea
          id="comment"
          rows={3}
          maxLength={2000}
          placeholder="Add a comment…"
          value={body}
          onChange={(e) => setBody(e.target.value)}
        />
        {postError && (
          <p className="error" role="alert">
            {postError}
          </p>
        )}
        <div className="actions">
          <button type="submit" disabled={posting || !body.trim()}>
            {posting ? 'Posting…' : 'Comment'}
          </button>
        </div>
      </form>
    </section>
  )
}
