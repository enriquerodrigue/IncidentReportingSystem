import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { useAuth } from '../auth/authState'

/**
 * Header + page body shared by every signed-in page.
 * minimal: no navigation (used while a temporary password must be changed).
 */
export function AppLayout({ children, minimal }: { children: ReactNode; minimal?: boolean }) {
  const { user, logout } = useAuth()
  if (!user) return null
  const isManager = user.role === 'SUPERVISOR' || user.role === 'ADMIN'

  return (
    <div className="layout">
      <header className="topbar">
        <div className="topbar-left">
          <div className="brand">
            <span className="brand-mark" aria-hidden="true">IR</span>
            <strong>Incident Reporting</strong>
          </div>
          {!minimal && (
            <nav className="nav" aria-label="Main">
              <NavLink to="/" end>
                Home
              </NavLink>
              <NavLink to="/report">Report incident</NavLink>
              <NavLink to="/my-reports">My reports</NavLink>
              {/* Role-specific links. The routes and the API enforce the same rules. */}
              {isManager && <NavLink to="/reports">All reports</NavLink>}
              {user.role === 'ADMIN' && <NavLink to="/admin/users">Users</NavLink>}
              {user.role === 'ADMIN' && <NavLink to="/admin/reference">Locations &amp; types</NavLink>}
            </nav>
          )}
        </div>
        <div className="topbar-user">
          {minimal ? (
            <span>{user.fullName}</span>
          ) : (
            <Link to="/account" className="account-link" title="Your account">
              {user.fullName}
            </Link>
          )}
          <span className={`role role-${user.role.toLowerCase()}`}>{user.role}</span>
          <button className="secondary" onClick={logout}>
            Sign out
          </button>
        </div>
      </header>

      <main className="content">{children}</main>
    </div>
  )
}
