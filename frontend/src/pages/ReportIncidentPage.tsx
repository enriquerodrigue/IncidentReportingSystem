import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage, fieldErrors } from '../api/client'
import { useAuth } from '../auth/authState'
import { AppLayout } from '../components/AppLayout'
import { Field } from '../components/Field'
import {
  nowForInput,
  SEVERITIES,
  type IncidentTypeOption,
  type LocationOption,
  type Severity,
  type SubmittedReport,
} from '../incidents/types'

interface ReportForm {
  title: string
  typeId: string
  locationId: string
  occurredAt: string
  severity: Severity
  description: string
}

const emptyForm = (): ReportForm => ({
  title: '',
  typeId: '',
  locationId: '',
  occurredAt: nowForInput(),
  severity: 'MEDIUM',
  description: '',
})

function validate(form: ReportForm): Record<string, string> {
  const errors: Record<string, string> = {}
  if (!form.title.trim()) errors.title = 'Give the report a short title'
  if (!form.typeId) errors.typeId = 'Choose a type'
  if (!form.locationId) errors.locationId = 'Choose a location'
  if (!form.occurredAt) errors.occurredAt = 'When did it happen?'
  else if (form.occurredAt > nowForInput()) errors.occurredAt = "Can't be in the future"
  if (!form.description.trim()) errors.description = 'Describe what happened'
  return errors
}

/** Any signed-in user can file a report. The author is taken from their login on the server. */
export function ReportIncidentPage() {
  const { user } = useAuth()
  const [locations, setLocations] = useState<LocationOption[]>([])
  const [types, setTypes] = useState<IncidentTypeOption[]>([])
  const [optionsError, setOptionsError] = useState<string | null>(null)

  const [form, setForm] = useState<ReportForm>(emptyForm)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [receipt, setReceipt] = useState<SubmittedReport | null>(null)

  useEffect(() => {
    let cancelled = false
    Promise.all([
      api.get<LocationOption[]>('/reference/locations'),
      api.get<IncidentTypeOption[]>('/reference/incident-types'),
    ])
      .then(([locationsResponse, typesResponse]) => {
        if (cancelled) return
        setLocations(locationsResponse.data)
        setTypes(typesResponse.data)
      })
      .catch((err) => {
        if (!cancelled) setOptionsError(errorMessage(err, 'Could not load the form options'))
      })
    return () => {
      cancelled = true
    }
  }, [])

  function update<K extends keyof ReportForm>(field: K, value: ReportForm[K]) {
    setForm((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: '' }))
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)
    const clientErrors = validate(form)
    setErrors(clientErrors)
    if (Object.keys(clientErrors).length > 0) return

    setSubmitting(true)
    try {
      const response = await api.post<SubmittedReport>('/incidents', {
        title: form.title.trim(),
        description: form.description.trim(),
        severity: form.severity,
        occurredAt: `${form.occurredAt}:00`,
        locationId: Number(form.locationId),
        typeId: Number(form.typeId),
      })
      setReceipt(response.data)
    } catch (err) {
      setErrors(fieldErrors(err))
      setFormError(errorMessage(err, 'Could not submit the report'))
    } finally {
      setSubmitting(false)
    }
  }

  if (!user) return null

  // Officers must belong to a supervisor before they can report (the backend refuses otherwise)
  if (user.role === 'OFFICER' && !user.supervisor) {
    return (
      <AppLayout>
        <section className="card narrow-page">
          <h1>Report an incident</h1>
          <p className="warning" role="alert">
            You can't submit reports yet because you haven't been assigned to a supervisor. Ask an admin to assign you
            one, then refresh this page.
          </p>
          <div className="actions">
            <Link to="/my-reports" className="button-link secondary">
              My reports
            </Link>
          </div>
        </section>
      </AppLayout>
    )
  }

  if (receipt) {
    return (
      <AppLayout>
        <section className="card narrow-page">
          <h1>Report submitted</h1>
          <p className="success" role="status">
            Your report <strong>{receipt.reference}</strong> has been recorded under your name
            {user.supervisor ? ` and sent to ${user.supervisor.fullName} for review.` : ' and sent for admin review.'}
          </p>
          <p className="muted">Keep the reference number if you need to follow up.</p>
          <div className="actions">
            <button
              onClick={() => {
                setReceipt(null)
                setForm(emptyForm())
              }}
            >
              Submit another report
            </button>
            <Link to={`/reports/${receipt.id}`} className="button-link secondary">
              View this report
            </Link>
            <Link to="/my-reports" className="button-link secondary">
              My reports
            </Link>
          </div>
        </section>
      </AppLayout>
    )
  }

  const selectedType = types.find((t) => String(t.id) === form.typeId)
  const selectedSeverity = SEVERITIES.find((s) => s.value === form.severity)

  return (
    <AppLayout>
      <div className="page-header">
        <h1>Report an incident</h1>
        <p className="muted">
          Submitting as <strong>{user.fullName}</strong>.{' '}
          {user.supervisor
            ? `Your supervisor, ${user.supervisor.fullName}, reviews it first, then an admin.`
            : 'Your report goes straight to an admin for review.'}
        </p>
      </div>

      <section className="card narrow-page">
        {optionsError && (
          <p className="error" role="alert">
            {optionsError}
          </p>
        )}
        <form className="stack-form" onSubmit={handleSubmit} noValidate>
          <Field id="title" label="Title" error={errors.title}>
            <input
              id="title"
              maxLength={200}
              placeholder="e.g. Side gate found unlocked"
              value={form.title}
              onChange={(e) => update('title', e.target.value)}
              aria-invalid={Boolean(errors.title)}
            />
          </Field>

          <div className="field-row">
            <Field id="typeId" label="Type" error={errors.typeId} hint={selectedType?.description ?? undefined}>
              <select
                id="typeId"
                value={form.typeId}
                onChange={(e) => update('typeId', e.target.value)}
                aria-invalid={Boolean(errors.typeId)}
              >
                <option value="">Choose…</option>
                {types.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.name}
                  </option>
                ))}
              </select>
            </Field>

            <Field id="locationId" label="Location" error={errors.locationId}>
              <select
                id="locationId"
                value={form.locationId}
                onChange={(e) => update('locationId', e.target.value)}
                aria-invalid={Boolean(errors.locationId)}
              >
                <option value="">Choose…</option>
                {locations.map((l) => (
                  <option key={l.id} value={l.id}>
                    {l.name}
                    {l.building ? ` (${l.building})` : ''}
                  </option>
                ))}
              </select>
            </Field>
          </div>

          <div className="field-row">
            <Field id="occurredAt" label="When it happened" error={errors.occurredAt}>
              <input
                id="occurredAt"
                type="datetime-local"
                max={nowForInput()}
                value={form.occurredAt}
                onChange={(e) => update('occurredAt', e.target.value)}
                aria-invalid={Boolean(errors.occurredAt)}
              />
            </Field>

            <Field id="severity" label="Severity" error={errors.severity} hint={selectedSeverity?.hint}>
              <select id="severity" value={form.severity} onChange={(e) => update('severity', e.target.value as Severity)}>
                {SEVERITIES.map((s) => (
                  <option key={s.value} value={s.value}>
                    {s.label}
                  </option>
                ))}
              </select>
            </Field>
          </div>

          <Field id="description" label="What happened" error={errors.description} hint={`${form.description.length}/5000`}>
            <textarea
              id="description"
              rows={7}
              maxLength={5000}
              placeholder="Describe what you saw, who was involved and any action taken."
              value={form.description}
              onChange={(e) => update('description', e.target.value)}
              aria-invalid={Boolean(errors.description)}
            />
          </Field>

          {formError && (
            <p className="error" role="alert">
              {formError}
            </p>
          )}

          <div className="actions">
            <button type="submit" disabled={submitting}>
              {submitting ? 'Submitting…' : 'Submit report'}
            </button>
          </div>
        </form>
      </section>
    </AppLayout>
  )
}
