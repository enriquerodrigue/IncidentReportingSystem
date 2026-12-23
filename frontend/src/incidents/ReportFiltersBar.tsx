import { useState, type FormEvent } from 'react'
import { SEVERITIES, STATUS_LABELS, type IncidentStatus, type ReportFilters, type Severity } from './types'
import { useReferenceData } from './useReferenceData'

const STATUSES = Object.keys(STATUS_LABELS) as IncidentStatus[]

/**
 * Search box + dropdown filters for a reports list. Dropdowns apply straight away;
 * the search text applies on Enter or the Search button.
 */
export function ReportFiltersBar({
  filters,
  onChange,
  includeInactive,
}: {
  filters: ReportFilters
  onChange: (next: ReportFilters) => void
  includeInactive?: boolean
}) {
  const { locations, types } = useReferenceData(includeInactive)
  const [q, setQ] = useState(filters.q ?? '')
  const active = Object.entries(filters).some(([key, value]) => key !== 'review' && value)

  function set<K extends keyof ReportFilters>(key: K, value: ReportFilters[K]) {
    onChange({ ...filters, [key]: value || undefined })
  }

  function submitSearch(event: FormEvent) {
    event.preventDefault()
    set('q', q.trim())
  }

  return (
    <form className="filters" onSubmit={submitSearch} role="search">
      <div className="search-box">
        <input
          type="search"
          aria-label="Search reports"
          placeholder="Search title, description or IR-000123"
          value={q}
          onChange={(e) => setQ(e.target.value)}
        />
        <button type="submit" className="secondary">
          Search
        </button>
      </div>
      <select aria-label="Status" value={filters.status ?? ''} onChange={(e) => set('status', e.target.value as IncidentStatus)}>
        <option value="">Any status</option>
        {STATUSES.map((s) => (
          <option key={s} value={s}>
            {STATUS_LABELS[s]}
          </option>
        ))}
      </select>
      <select aria-label="Severity" value={filters.severity ?? ''} onChange={(e) => set('severity', e.target.value as Severity)}>
        <option value="">Any severity</option>
        {SEVERITIES.map((s) => (
          <option key={s.value} value={s.value}>
            {s.label}
          </option>
        ))}
      </select>
      <select aria-label="Type" value={filters.typeId ?? ''} onChange={(e) => set('typeId', e.target.value)}>
        <option value="">Any type</option>
        {types.map((t) => (
          <option key={t.id} value={t.id}>
            {t.name}
            {t.active ? '' : ' (retired)'}
          </option>
        ))}
      </select>
      <select aria-label="Location" value={filters.locationId ?? ''} onChange={(e) => set('locationId', e.target.value)}>
        <option value="">Any location</option>
        {locations.map((l) => (
          <option key={l.id} value={l.id}>
            {l.name}
            {l.active ? '' : ' (retired)'}
          </option>
        ))}
      </select>
      <label className="date-filter">
        <span>From</span>
        <input type="date" aria-label="From date" value={filters.from ?? ''} max={filters.to} onChange={(e) => set('from', e.target.value)} />
      </label>
      <label className="date-filter">
        <span>To</span>
        <input type="date" aria-label="To date" value={filters.to ?? ''} min={filters.from} onChange={(e) => set('to', e.target.value)} />
      </label>
      {active && (
        <button
          type="button"
          className="link-button"
          onClick={() => {
            setQ('')
            onChange({ review: filters.review })
          }}
        >
          Clear filters
        </button>
      )}
    </form>
  )
}
