import { lazy, Suspense, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { useAuth } from '../auth/authState'
import { AppLayout } from '../components/AppLayout'
import { StatTile } from '../dashboard/StatTile'
import type { MyStats } from '../dashboard/types'

// The charts library is large, so the dashboard loads only for people who see it (supervisors and admins)
const Dashboard = lazy(() => import('../dashboard/Dashboard').then((m) => ({ default: m.Dashboard })))

/**
 * Home. Everyone sees their own numbers; supervisors and admins also get the dashboard of all reports.
 */
export function HomePage() {
  const { user } = useAuth()
  const [mine, setMine] = useState<MyStats | null>(null)

  useEffect(() => {
    let cancelled = false
    api
      .get<MyStats>('/stats/me')
      .then((r) => {
        if (!cancelled) setMine(r.data)
      })
      .catch(() => {
        /* tiles just don't show */
      })
    return () => {
      cancelled = true
    }
  }, [])

  if (!user) return null
  const isManager = user.role === 'SUPERVISOR' || user.role === 'ADMIN'

  return (
    <AppLayout>
      <div className="page-header page-header-row">
        <div>
          <h1>Welcome, {user.fullName.split(' ')[0]}</h1>
          <p className="muted">
            {isManager ? 'Your queues and how incidents are trending.' : 'Your reports and anything assigned to you.'}
          </p>
        </div>
        <Link to="/report" className="button-link">
          Report an incident
        </Link>
      </div>

      {mine && (
        <div className="stat-row">
          {user.role === 'SUPERVISOR' && (
            <StatTile label="Waiting for your review" value={mine.supervisorQueue} to="/reports?review=MY_QUEUE" />
          )}
          <StatTile label="Assigned to you (open)" value={mine.assignedOpen} to="/my-reports?view=assigned" />
          <StatTile label="Reports you've submitted" value={mine.submitted} to="/my-reports" />
          {!isManager && (
            <>
              <StatTile label="Waiting for review" value={mine.awaitingReview} to="/my-reports" />
              <StatTile label="Reviewed" value={mine.reviewed} to="/my-reports" />
            </>
          )}
        </div>
      )}

      {isManager && (
        <>
          <h2 className="dashboard-title">All reports</h2>
          <Suspense fallback={<p className="muted">Loading dashboard…</p>}>
            <Dashboard />
          </Suspense>
        </>
      )}
    </AppLayout>
  )
}
