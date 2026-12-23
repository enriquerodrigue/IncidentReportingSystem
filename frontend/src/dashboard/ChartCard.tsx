import { useId, type ReactNode } from 'react'
import type { Count } from './types'

/**
 * A titled card around one chart, with a "View data" table underneath so every
 * value is readable without the chart (screen readers, exact numbers, printing).
 */
export function ChartCard({
  title,
  subtitle,
  data,
  labelHeader,
  children,
  wide,
}: {
  title: string
  subtitle?: string
  data: Count[]
  labelHeader: string
  children: ReactNode
  wide?: boolean
}) {
  const id = useId()
  const empty = data.every((d) => d.count === 0)
  return (
    <section className={`card chart-card${wide ? ' wide' : ''}`} aria-labelledby={id}>
      <header className="chart-header">
        <h2 id={id}>{title}</h2>
        {subtitle && <p className="muted small">{subtitle}</p>}
      </header>
      {empty ? <p className="muted chart-empty">No reports in this period.</p> : children}
      {!empty && (
        <details className="chart-data">
          <summary>View data</summary>
          <table className="table compact-table">
            <thead>
              <tr>
                <th>{labelHeader}</th>
                <th className="num">Reports</th>
              </tr>
            </thead>
            <tbody>
              {data.map((d) => (
                <tr key={d.label}>
                  <td>{d.label}</td>
                  <td className="num">{d.count}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      )}
    </section>
  )
}
