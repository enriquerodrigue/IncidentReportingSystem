// Shapes returned by /api/stats (see DashboardStats / MyStats in Java)

export interface Count {
  label: string
  count: number
}

export interface DashboardStats {
  from: string
  to: string
  total: number
  openWork: number
  awaitingSupervisor: number
  awaitingAdmin: number
  byLocation: Count[]
  byType: Count[]
  bySeverity: Count[]
  byStatus: Count[]
  byHourOfDay: Count[]
  byDay: Count[]
}

export interface MyStats {
  submitted: number
  awaitingReview: number
  reviewed: number
  assignedOpen: number
  supervisorQueue: number
}
