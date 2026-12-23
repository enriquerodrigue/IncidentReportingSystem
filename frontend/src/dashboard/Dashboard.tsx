import { useEffect, useState } from 'react'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../auth/authState'
import { ChartCard } from './ChartCard'
import { ColumnChart, DailyTrendChart, RankedBarChart } from './charts'
import { StatTile } from './StatTile'
import type { DashboardStats } from './types'

const RANGES = [
  { days: 7, label: '7 days' },
  { days: 30, label: '30 days' },
  { days: 90, label: '90 days' },
  { days: 365, label: '12 months' },
]

function isoDay(date: Date): string {
  const offsetMs = date.getTimezoneOffset() * 60_000
  return new Date(date.getTime() - offsetMs).toISOString().slice(0, 10)
}

function daysAgo(days: number): string {
  const d = new Date()
  d.setDate(d.getDate() - (days - 1))
  return isoDay(d)
}

const SEVERITY_LABELS: Record<string, string> = { LOW: 'Low', MEDIUM: 'Medium', HIGH: 'High', CRITICAL: 'Critical' }

/** Supervisor/admin overview: today's queues plus trends by day, hour, location, type and severity. */
export function Dashboard() {
  const { user } = useAuth()
  // Read the clock once, when the dashboard opens
  const [today] = useState(() => isoDay(new Date()))
  const [presetStarts] = useState(() => new Map(RANGES.map((r) => [r.days, daysAgo(r.days)])))
  const [from, setFrom] = useState(() => presetStarts.get(30)!)
  const [to, setTo] = useState(today)
  const [stats, setStats] = useState<DashboardStats | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    api
      .get<DashboardStats>('/stats/dashboard', { params: { from, to } })
      .then((r) => {
        if (!cancelled) {
          setStats(r.data)
          setError(null)
        }
      })
      .catch((err) => {
        if (!cancelled) setError(errorMessage(err, 'Could not load the dashboard'))
      })
    return () => {
      cancelled = true
    }
  }, [from, to])

  const activePreset = to === today ? RANGES.find((r) => presetStarts.get(r.days) === from)?.days : undefined
  const rangeQuery = `from=${from}&to=${to}`
  const isAdmin = user?.role === 'ADMIN'

  return (
    <div className="dashboard">
      <div className="dashboard-filters" role="group" aria-label="Date range">
        <div className="segmented">
          {RANGES.map((r) => (
            <button
              key={r.days}
              className={activePreset === r.days ? 'segment active' : 'segment'}
              aria-pressed={activePreset === r.days}
              onClick={() => {
                setFrom(presetStarts.get(r.days)!)
                setTo(today)
              }}
            >
              {r.label}
            </button>
          ))}
        </div>
        <label className="date-filter">
          <span>From</span>
          <input type="date" aria-label="Dashboard from date" value={from} max={to} onChange={(e) => e.target.value && setFrom(e.target.value)} />
        </label>
        <label className="date-filter">
          <span>To</span>
          <input type="date" aria-label="Dashboard to date" value={to} min={from} max={today} onChange={(e) => e.target.value && setTo(e.target.value)} />
        </label>
      </div>

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!stats && !error && <p className="muted">Loading…</p>}

      {stats && (
        <>
          <div className="stat-row">
            <StatTile label="Reports in this period" value={stats.total} to={`/reports?${rangeQuery}`} />
            <StatTile label="Open or in progress" value={stats.openWork} hint="right now" />
            <StatTile
              label="Awaiting supervisor"
              value={stats.awaitingSupervisor}
              hint="right now"
              to={isAdmin ? '/reports?review=AWAITING_SUPERVISOR' : '/reports?review=MY_QUEUE'}
            />
            <StatTile label="Awaiting admin" value={stats.awaitingAdmin} hint="right now" to="/reports?review=AWAITING_ADMIN" />
          </div>

          <div className="chart-grid">
            <ChartCard title="Reports per day" subtitle="By when the incident happened" data={stats.byDay} labelHeader="Day" wide>
              <DailyTrendChart data={stats.byDay} />
            </ChartCard>
            <ChartCard title="Time of day" subtitle="Hour the incident happened" data={stats.byHourOfDay} labelHeader="Hour" wide>
              <ColumnChart data={stats.byHourOfDay} />
            </ChartCard>
            <ChartCard title="By location" data={stats.byLocation} labelHeader="Location">
              <RankedBarChart data={stats.byLocation} />
            </ChartCard>
            <ChartCard title="By type" data={stats.byType} labelHeader="Type">
              <RankedBarChart data={stats.byType} />
            </ChartCard>
            <ChartCard
              title="By severity"
              data={stats.bySeverity.map((s) => ({ ...s, label: SEVERITY_LABELS[s.label] ?? s.label }))}
              labelHeader="Severity"
            >
              <ColumnChart
                data={stats.bySeverity.map((s) => ({ ...s, label: SEVERITY_LABELS[s.label] ?? s.label }))}
                height={200}
              />
            </ChartCard>
          </div>
        </>
      )}
    </div>
  )
}
