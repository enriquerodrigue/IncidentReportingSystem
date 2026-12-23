import type { FormEvent, ReactNode } from 'react'

/** Centered card with the app logo, used by the signed-out pages (login, forgot / reset password). */
export function AuthCard({
  subtitle,
  onSubmit,
  children,
}: {
  subtitle: string
  onSubmit?: (event: FormEvent) => void
  children: ReactNode
}) {
  return (
    <main className="centered">
      <form className="card login-card" onSubmit={onSubmit} noValidate>
        <div className="brand">
          <span className="brand-mark" aria-hidden="true">IR</span>
          <div>
            <h1>Incident Reporting</h1>
            <p className="muted">{subtitle}</p>
          </div>
        </div>
        {children}
      </form>
    </main>
  )
}
