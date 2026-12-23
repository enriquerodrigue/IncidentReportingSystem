import type { ReactNode } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { useAuth } from './authState'
import type { Role } from './types'

interface RequireAuthProps {
  children: ReactNode
  /** If given, only these roles may see the page. Leave out to allow any signed-in user. */
  roles?: Role[]
}

/**
 * Wraps pages that need a logged-in user (and optionally a specific role).
 * This only controls what the UI shows; the backend enforces the same rules on every API call,
 * so hiding a page here is a convenience, not the actual security.
 */
export function RequireAuth({ children, roles }: RequireAuthProps) {
  const { user, loading } = useAuth()
  const location = useLocation()

  if (loading) {
    return <div className="centered muted">Loading…</div>
  }
  if (!user) {
    // remember where they were going, so login can send them back there
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  // A temporary password from an admin must be replaced before anything else (the API enforces this too)
  if (user.mustChangePassword && location.pathname !== '/account') {
    return <Navigate to="/account" replace />
  }
  if (roles && !roles.includes(user.role)) {
    return (
      <main className="centered">
        <div className="card narrow">
          <h1>Access denied</h1>
          <p className="muted">Your account ({user.role}) doesn't have access to this page.</p>
          <p>
            <Link to="/">Back to home</Link>
          </p>
        </div>
      </main>
    )
  }
  return <>{children}</>
}
