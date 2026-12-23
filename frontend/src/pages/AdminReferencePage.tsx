import { useEffect, useState, type FormEvent } from 'react'
import { api, errorMessage, fieldErrors } from '../api/client'
import { AppLayout } from '../components/AppLayout'
import type { IncidentTypeOption, LocationOption } from '../incidents/types'

/**
 * ADMIN only: the locations and incident types offered on the report form.
 * Nothing is deleted. Retiring hides an entry from new reports but keeps it on old ones.
 */
export function AdminReferencePage() {
  return (
    <AppLayout>
      <div className="page-header">
        <h1>Locations &amp; incident types</h1>
        <p className="muted">What people can choose when they report an incident. Retired entries stay on old reports.</p>
      </div>
      <div className="reference-grid">
        <ReferenceEditor<LocationOption>
          title="Locations"
          endpoint="/reference/locations"
          fields={[
            { key: 'name', label: 'Name', required: true, maxLength: 100 },
            { key: 'building', label: 'Building', maxLength: 100 },
            { key: 'floor', label: 'Floor', maxLength: 20 },
          ]}
          describe={(l: LocationOption) => [l.building, l.floor && `floor ${l.floor}`].filter(Boolean).join(', ')}
        />
        <ReferenceEditor<IncidentTypeOption>
          title="Incident types"
          endpoint="/reference/incident-types"
          fields={[
            { key: 'name', label: 'Name', required: true, maxLength: 100 },
            { key: 'description', label: 'Description', maxLength: 255 },
          ]}
          describe={(t: IncidentTypeOption) => t.description ?? ''}
        />
      </div>
    </AppLayout>
  )
}

interface FieldSpec {
  key: string
  label: string
  required?: boolean
  maxLength: number
}

type Entry = { id: number; name: string; active: boolean }

/** Reads one of the editable fields off an entry. */
const fieldOf = (entry: Entry, key: string) => (entry as unknown as Record<string, unknown>)[key]

/** A list with an add form, inline editing and retire/restore. Shared by locations and incident types. */
function ReferenceEditor<T extends Entry>({
  title,
  endpoint,
  fields,
  describe,
}: {
  title: string
  endpoint: string
  fields: FieldSpec[]
  describe: (entry: T) => string
}) {
  const blank = () => Object.fromEntries(fields.map((f) => [f.key, ''])) as Record<string, string>
  const [entries, setEntries] = useState<T[] | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [draft, setDraft] = useState<Record<string, string>>(blank)
  const [addError, setAddError] = useState<string | null>(null)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editDraft, setEditDraft] = useState<Record<string, string>>({})
  const [rowError, setRowError] = useState<{ id: number; text: string } | null>(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let cancelled = false
    api
      .get<T[]>(endpoint, { params: { includeInactive: true } })
      .then((r) => {
        if (!cancelled) setEntries(r.data)
      })
      .catch((err) => {
        if (!cancelled) setLoadError(errorMessage(err, `Could not load ${title.toLowerCase()}`))
      })
    return () => {
      cancelled = true
    }
  }, [endpoint, title])

  function problem(err: unknown, fallback: string) {
    const f = fieldErrors(err)
    return Object.values(f)[0] ?? errorMessage(err, fallback)
  }

  async function add(event: FormEvent) {
    event.preventDefault()
    if (!draft.name.trim()) {
      setAddError('Name is required')
      return
    }
    setSaving(true)
    setAddError(null)
    try {
      const response = await api.post<T>(endpoint, draft)
      setEntries((current) => [...(current ?? []), response.data].sort((a, b) => a.name.localeCompare(b.name)))
      setDraft(blank())
    } catch (err) {
      setAddError(problem(err, 'Could not add it'))
    } finally {
      setSaving(false)
    }
  }

  async function save(entry: T, changes: Record<string, unknown>) {
    setSaving(true)
    setRowError(null)
    try {
      const body = { ...Object.fromEntries(fields.map((f) => [f.key, fieldOf(entry, f.key) ?? ''])), active: entry.active, ...changes }
      const response = await api.put<T>(`${endpoint}/${entry.id}`, body)
      setEntries((current) => (current ?? []).map((e) => (e.id === entry.id ? response.data : e)))
      setEditingId(null)
    } catch (err) {
      setRowError({ id: entry.id, text: problem(err, 'Could not save') })
    } finally {
      setSaving(false)
    }
  }

  const activeCount = entries?.filter((e) => e.active).length ?? 0

  return (
    <section className="card">
      <h2>
        {title} {entries && <span className="muted small">({activeCount} in use)</span>}
      </h2>

      <form className="inline-add" onSubmit={add}>
        {fields.map((f) => (
          <input
            key={f.key}
            aria-label={`New ${title.toLowerCase().replace(/s$/, '')} ${f.label.toLowerCase()}`}
            placeholder={f.label + (f.required ? '' : ' (optional)')}
            maxLength={f.maxLength}
            value={draft[f.key]}
            onChange={(e) => setDraft((d) => ({ ...d, [f.key]: e.target.value }))}
          />
        ))}
        <button type="submit" disabled={saving}>
          Add
        </button>
      </form>
      {addError && (
        <p className="error" role="alert">
          {addError}
        </p>
      )}

      {loadError && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {!entries && !loadError && <p className="muted">Loading…</p>}
      {entries && (
        <ul className="reference-list">
          {entries.map((entry) => (
            <li key={entry.id} className={entry.active ? undefined : 'retired'}>
              {editingId === entry.id ? (
                <form
                  className="inline-edit"
                  onSubmit={(e) => {
                    e.preventDefault()
                    save(entry, editDraft)
                  }}
                >
                  {fields.map((f) => (
                    <input
                      key={f.key}
                      aria-label={f.label}
                      placeholder={f.label}
                      maxLength={f.maxLength}
                      value={editDraft[f.key] ?? ''}
                      onChange={(e) => setEditDraft((d) => ({ ...d, [f.key]: e.target.value }))}
                    />
                  ))}
                  <button type="submit" disabled={saving}>
                    Save
                  </button>
                  <button type="button" className="secondary" onClick={() => setEditingId(null)}>
                    Cancel
                  </button>
                </form>
              ) : (
                <>
                  <div>
                    <strong>{entry.name}</strong>
                    {!entry.active && <span className="badge retired-badge">Retired</span>}
                    <div className="muted small">{describe(entry)}</div>
                  </div>
                  <div className="row-actions">
                    <button
                      className="link-button"
                      onClick={() => {
                        setEditingId(entry.id)
                        setEditDraft(Object.fromEntries(fields.map((f) => [f.key, String(fieldOf(entry, f.key) ?? '')])))
                      }}
                    >
                      Edit
                    </button>
                    <button className="link-button" disabled={saving} onClick={() => save(entry, { active: !entry.active })}>
                      {entry.active ? 'Retire' : 'Restore'}
                    </button>
                  </div>
                </>
              )}
              {rowError?.id === entry.id && <div className="field-error">{rowError.text}</div>}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
