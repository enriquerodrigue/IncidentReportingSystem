import { Link } from 'react-router-dom'

/** A headline number. Clicking it opens the matching filtered list. */
export function StatTile({ label, value, to, hint }: { label: string; value: number | string; to?: string; hint?: string }) {
  const content = (
    <>
      <span className="stat-value">{value}</span>
      <span className="stat-label">{label}</span>
      {hint && <span className="stat-hint">{hint}</span>}
    </>
  )
  return to ? (
    <Link to={to} className="stat-tile">
      {content}
    </Link>
  ) : (
    <div className="stat-tile">{content}</div>
  )
}
