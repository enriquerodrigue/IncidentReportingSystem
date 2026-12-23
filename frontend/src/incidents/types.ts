// Shapes returned by /api/incidents and /api/reference (see the Java DTOs)

export type Severity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export type IncidentStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED'

export interface LocationOption {
  id: number
  name: string
  building: string | null
  floor: string | null
  /** false = retired: kept on old reports, not offered for new ones */
  active: boolean
}

export interface IncidentTypeOption {
  id: number
  name: string
  description: string | null
  active: boolean
}

export interface PersonRef {
  id: number
  username: string
  fullName: string
}

export interface SubmittedReport {
  id: number
  reference: string
  status: IncidentStatus
  reportedAt: string
}

export interface IncidentSummary {
  id: number
  reference: string
  title: string
  severity: Severity
  status: IncidentStatus
  type: string
  location: string
  occurredAt: string
  reportedAt: string
  reportedBy: PersonRef
  assignedTo: PersonRef | null
  reviewStage: ReviewStage
  /** true for officers' reports: their supervisor reviews before an admin */
  requiresSupervisorReview: boolean
  /** the author's current supervisor, who should do step 1 (null if not needed or none assigned) */
  responsibleSupervisor: PersonRef | null
  supervisorReviewedBy: PersonRef | null
  supervisorReviewedAt: string | null
  /** admin step */
  reviewed: boolean
  reviewedAt: string | null
  reviewedBy: PersonRef | null
}

export interface IncidentDetail extends IncidentSummary {
  description: string
  building: string | null
  floor: string | null
  reporterEmail: string
  assignedTo: PersonRef | null
  resolution: string | null
  resolvedAt: string | null
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export type EventType =
  | 'SUBMITTED'
  | 'SUPERVISOR_REVIEWED'
  | 'SUPERVISOR_REVIEW_UNDONE'
  | 'ADMIN_REVIEWED'
  | 'ADMIN_REVIEW_UNDONE'
  | 'ASSIGNED'
  | 'UNASSIGNED'
  | 'STATUS_CHANGED'

/** One line of a report's timeline: an event or a comment */
export interface ActivityItem {
  key: string
  kind: 'EVENT' | 'COMMENT'
  type: EventType | null
  detail: string | null
  body: string | null
  actor: PersonRef
  createdAt: string
}

/** Filters for the reports lists (all optional) */
export interface ReportFilters {
  review?: ReviewFilter
  status?: IncidentStatus
  severity?: Severity
  typeId?: string
  locationId?: string
  from?: string
  to?: string
  q?: string
}

export type ReviewStage = 'AWAITING_SUPERVISOR' | 'AWAITING_ADMIN' | 'REVIEWED'
export type ReviewFilter = 'ALL' | 'AWAITING_SUPERVISOR' | 'AWAITING_ADMIN' | 'REVIEWED' | 'MY_QUEUE'

export const REVIEW_STAGE_LABELS: Record<ReviewStage, string> = {
  AWAITING_SUPERVISOR: 'Awaiting supervisor',
  AWAITING_ADMIN: 'Awaiting admin',
  REVIEWED: 'Reviewed',
}

/** Who may open the "All reports" list (the backend enforces the same rule). */
export const CAN_SEE_ALL_REPORTS = ['SUPERVISOR', 'ADMIN'] as const

export const SEVERITIES: { value: Severity; label: string; hint: string }[] = [
  { value: 'LOW', label: 'Low', hint: 'Minor, no immediate risk' },
  { value: 'MEDIUM', label: 'Medium', hint: 'Needs attention this shift' },
  { value: 'HIGH', label: 'High', hint: 'Needs attention soon' },
  { value: 'CRITICAL', label: 'Critical', hint: 'Danger to people or property right now' },
]

export const STATUS_LABELS: Record<IncidentStatus, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
}

/** "2026-12-18T09:30:00" -> "Dec 18, 2026, 9:30 AM" in the viewer's locale */
export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })
}

/** Current local time in the format a datetime-local input expects: "2026-12-18T15:40" */
export function nowForInput(): string {
  const now = new Date()
  now.setSeconds(0, 0)
  const offsetMs = now.getTimezoneOffset() * 60_000
  return new Date(now.getTime() - offsetMs).toISOString().slice(0, 16)
}
