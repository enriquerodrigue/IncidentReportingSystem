import { useState } from 'react'
import { api, errorMessage } from '../api/client'
import { useAuth } from '../auth/authState'
import { formatDateTime, type IncidentDetail } from './types'

type StepState = 'done' | 'current' | 'pending' | 'skipped'

/**
 * Review (sign-off). Officers' reports normally go to their assigned supervisor, then an admin.
 * An admin can review at any time; if they go first, the supervisor step is no longer needed.
 * Buttons only appear for the person allowed to press them; the backend enforces the same rules.
 */
export function ReviewPanel({ report, onChange }: { report: IncidentDetail; onChange: (r: IncidentDetail) => void }) {
  const { user } = useAuth()
  const [reviewError, setReviewError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const isAdmin = user?.role === 'ADMIN'
  const isResponsibleSupervisor =
    user?.role === 'SUPERVISOR' && report.responsibleSupervisor != null && report.responsibleSupervisor.id === user.id
  const supervisorStepSkipped = !report.requiresSupervisorReview || (report.reviewed && !report.supervisorReviewedBy)
  const supervisorStep: StepState = supervisorStepSkipped ? 'skipped' : report.supervisorReviewedBy ? 'done' : 'current'
  const adminStep: StepState = report.reviewed ? 'done' : 'current'

  /** step "supervisor" = /supervisor-review, step "admin" = /review */
  async function setReviewed(step: 'supervisor' | 'admin', reviewed: boolean) {
    setReviewError(null)
    setSaving(true)
    const url = `/incidents/${report.id}/${step === 'supervisor' ? 'supervisor-review' : 'review'}`
    try {
      const response = reviewed ? await api.post<IncidentDetail>(url) : await api.delete<IncidentDetail>(url)
      onChange(response.data)
    } catch (err) {
      setReviewError(errorMessage(err, 'Could not update the review'))
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="panel">
    <h2 className="section-title">Review</h2>
    <ol className="review-steps">
      <li className={`review-step ${supervisorStep}`}>
        <span className="step-dot" aria-hidden="true">{supervisorStep === 'done' ? '✓' : '1'}</span>
        <div>
          <div className="step-title">Supervisor review</div>
          <div className="step-body">
            {!report.requiresSupervisorReview
              ? 'Not needed: this report was not written by an officer.'
              : supervisorStepSkipped
                ? 'Not needed: an admin reviewed this report directly.'
                : report.supervisorReviewedBy
                ? `Reviewed by ${report.supervisorReviewedBy.fullName} on ${formatDateTime(report.supervisorReviewedAt)}`
                : report.responsibleSupervisor
                  ? `Waiting for ${report.responsibleSupervisor.fullName}`
                  : 'Waiting: the officer has no supervisor assigned. An admin can assign one on Manage users.'}
          </div>
        </div>
        <div className="step-actions">
          {isResponsibleSupervisor && !report.reviewed && (
            report.supervisorReviewedBy ? (
              <button className="secondary" disabled={saving} onClick={() => setReviewed('supervisor', false)}>
                Undo my review
              </button>
            ) : (
              <button disabled={saving} onClick={() => setReviewed('supervisor', true)}>
                Mark as reviewed
              </button>
            )
          )}
        </div>
      </li>

      <li className={`review-step ${adminStep}`}>
        <span className="step-dot" aria-hidden="true">{adminStep === 'done' ? '✓' : '2'}</span>
        <div>
          <div className="step-title">Admin review</div>
          <div className="step-body">
            {report.reviewedBy
              ? `Reviewed by ${report.reviewedBy.fullName} on ${formatDateTime(report.reviewedAt)}`
              : report.reviewStage === 'AWAITING_SUPERVISOR'
                ? 'Waiting for an admin. Reviewing now skips the supervisor step.'
                : 'Waiting for an admin'}
          </div>
        </div>
        <div className="step-actions">
          {isAdmin && (
            report.reviewed ? (
              <button className="secondary" disabled={saving} onClick={() => setReviewed('admin', false)}>
                Undo review
              </button>
            ) : (
              <button disabled={saving} onClick={() => setReviewed('admin', true)}>
                Mark as reviewed
              </button>
            )
          )}
        </div>
      </li>
    </ol>
    {reviewError && (
      <p className="error" role="alert">
        {reviewError}
      </p>
    )}
    </section>
  )
}
