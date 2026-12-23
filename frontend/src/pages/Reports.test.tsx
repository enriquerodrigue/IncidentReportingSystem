import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { mockGet } from '../test/mockApi'
import { AuthContext, type AuthState } from '../auth/authState'
import { RequireAuth } from '../auth/RequireAuth'
import type { Role, User } from '../auth/types'
import type { IncidentDetail, IncidentSummary } from '../incidents/types'
import { ReportDetailPage } from './ReportDetailPage'
import { ReportIncidentPage } from './ReportIncidentPage'
import { ReportsPage } from './ReportsPage'

const SUPERVISOR_ID = 4

function userWithRole(role: Role, overrides: Partial<User> = {}): User {
  return {
    id: role === 'SUPERVISOR' ? SUPERVISOR_ID : 1,
    username: role.toLowerCase(),
    email: `${role.toLowerCase()}@x.local`,
    fullName: `Test ${role}`,
    role,
    active: true,
    supervisor: role === 'OFFICER' ? { id: SUPERVISOR_ID, username: 'supervisor', fullName: 'Sam Supervisor' } : null,
    ...overrides,
  }
}

function renderAt(url: string, role: Role, overrides: Partial<User> = {}) {
  const auth: AuthState = { user: userWithRole(role, overrides), loading: false, login: vi.fn(), logout: vi.fn(), updateUser: vi.fn() }
  return render(
    <AuthContext.Provider value={auth}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/report" element={<RequireAuth><ReportIncidentPage /></RequireAuth>} />
          <Route path="/my-reports" element={<RequireAuth><ReportsPage scope="mine" /></RequireAuth>} />
          <Route path="/reports" element={<RequireAuth roles={['SUPERVISOR', 'ADMIN']}><ReportsPage scope="all" /></RequireAuth>} />
          <Route path="/reports/:id" element={<RequireAuth><ReportDetailPage /></RequireAuth>} />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

const summary: IncidentSummary = {
  id: 7,
  reference: 'IR-000007',
  title: 'Side gate unlocked',
  severity: 'HIGH',
  status: 'OPEN',
  type: 'Trespassing',
  location: 'Perimeter Fence',
  occurredAt: '2026-12-18T09:30:00',
  reportedAt: '2026-12-18T09:45:00',
  reportedBy: { id: 2, username: 'officer1', fullName: 'Olivia Officer' },
  assignedTo: null,
  reviewStage: 'AWAITING_SUPERVISOR',
  requiresSupervisorReview: true,
  responsibleSupervisor: { id: SUPERVISOR_ID, username: 'supervisor', fullName: 'Sam Supervisor' },
  supervisorReviewedBy: null,
  supervisorReviewedAt: null,
  reviewed: false,
  reviewedAt: null,
  reviewedBy: null,
}

const detail: IncidentDetail = {
  ...summary,
  description: 'Padlock cut. Gate found open at 09:30.',
  building: null,
  floor: null,
  reporterEmail: 'officer1@incidents.local',
  assignedTo: null,
  resolution: null,
  resolvedAt: null,
}

const onePage = { content: [summary], page: 0, size: 20, totalElements: 1, totalPages: 1 }

describe('ReportIncidentPage', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('blocks officers who have no supervisor', () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [] })
    renderAt('/report', 'OFFICER', { supervisor: null })

    expect(screen.getByRole('alert')).toHaveTextContent("haven't been assigned to a supervisor")
    expect(screen.queryByRole('button', { name: 'Submit report' })).not.toBeInTheDocument()
  })

  function mockOptions() {
    vi.spyOn(api, 'get').mockImplementation((url: string) =>
      Promise.resolve({
        data: url.endsWith('/locations')
          ? [{ id: 3, name: 'Lobby', building: 'Building A', floor: 'G' }]
          : [{ id: 5, name: 'Theft', description: 'Property stolen or missing' }],
      }),
    )
  }

  it('validates before sending', async () => {
    mockOptions()
    const post = vi.spyOn(api, 'post')
    renderAt('/report', 'OFFICER')
    await screen.findByRole('option', { name: 'Lobby (Building A)' })

    fireEvent.click(screen.getByRole('button', { name: 'Submit report' }))

    expect(screen.getByText('Give the report a short title')).toBeInTheDocument()
    expect(screen.getByText('Choose a location')).toBeInTheDocument()
    expect(screen.getByText('Describe what happened')).toBeInTheDocument()
    expect(post).not.toHaveBeenCalled()
  })

  it('submits and shows the reference number', async () => {
    mockOptions()
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: { id: 12, reference: 'IR-000012', status: 'OPEN', reportedAt: '2026-12-18T10:00:00' },
    })
    renderAt('/report', 'OFFICER')
    await screen.findByRole('option', { name: 'Lobby (Building A)' })

    fireEvent.change(screen.getByLabelText('Title'), { target: { value: 'Laptop missing' } })
    fireEvent.change(screen.getByLabelText('Type'), { target: { value: '5' } })
    fireEvent.change(screen.getByLabelText('Location'), { target: { value: '3' } })
    fireEvent.change(screen.getByLabelText('When it happened'), { target: { value: '2026-12-18T08:15' } })
    fireEvent.change(screen.getByLabelText('What happened'), { target: { value: 'Laptop gone from desk 4.' } })
    fireEvent.click(screen.getByRole('button', { name: 'Submit report' }))

    expect(await screen.findByRole('status')).toHaveTextContent('IR-000012')
    expect(post).toHaveBeenCalledWith('/incidents', {
      title: 'Laptop missing',
      description: 'Laptop gone from desk 4.',
      severity: 'MEDIUM',
      occurredAt: '2026-12-18T08:15:00',
      locationId: 3,
      typeId: 5,
    })
  })
})

describe('Reports pages', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('All reports is closed to officers', () => {
    const get = vi.spyOn(api, 'get')
    renderAt('/reports', 'OFFICER')

    expect(screen.getByText('Access denied')).toBeInTheDocument()
    expect(get).not.toHaveBeenCalled()
  })

  it.each<Role>(['SUPERVISOR', 'ADMIN'])('All reports lists every report with its author for %s', async (role) => {
    const get = mockGet({ '/incidents': onePage })
    renderAt('/reports', role)

    expect(await screen.findByText('Side gate unlocked')).toBeInTheDocument()
    expect(screen.getByText('Olivia Officer')).toBeInTheDocument()
    const row = screen.getByText('IR-000007').closest('tr')!
    expect(within(row).getByText('Awaiting supervisor')).toBeInTheDocument()
    expect(get).toHaveBeenCalledWith('/incidents', { params: { page: 0, size: 20, review: 'ALL' } })
  })

  it.each([
    ['ADMIN', 'Ready for admin', 'AWAITING_ADMIN'],
    ['SUPERVISOR', 'Waiting for me', 'MY_QUEUE'],
  ] as const)('%s sees a "%s" tab', async (role, tab, filter) => {
    const get = mockGet({ '/incidents': onePage })
    renderAt('/reports', role)
    await screen.findByText('Side gate unlocked')

    fireEvent.click(screen.getByRole('tab', { name: tab }))

    await waitFor(() =>
      expect(get).toHaveBeenLastCalledWith('/incidents', { params: { page: 0, size: 20, review: filter } }),
    )
  })

  it('My reports asks only for the user\'s own reports and hides the author column', async () => {
    const get = mockGet({ '/incidents': onePage })
    renderAt('/my-reports', 'OFFICER')

    expect(await screen.findByText('Side gate unlocked')).toBeInTheDocument()
    expect(get).toHaveBeenCalledWith('/incidents/mine', { params: { page: 0, size: 20 } })
    expect(screen.queryByText('Reported by')).not.toBeInTheDocument()
  })

  it('an officer can open their own report but gets no review button', async () => {
    mockGet({ '/incidents/7': detail, '/incidents/7/activity': [] })
    renderAt('/reports/7', 'OFFICER')

    expect(await screen.findByText('Padlock cut. Gate found open at 09:30.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mark as reviewed' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: '← My reports' })).toBeInTheDocument()
  })

  it("the officer's own supervisor can do step 1", async () => {
    mockGet({ '/incidents/7': detail, '/incidents/7/activity': [] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: {
        ...detail,
        reviewStage: 'AWAITING_ADMIN',
        supervisorReviewedBy: { id: SUPERVISOR_ID, username: 'supervisor', fullName: 'Sam Supervisor' },
        supervisorReviewedAt: '2026-12-18T16:00:00',
      },
    })
    renderAt('/reports/7', 'SUPERVISOR')

    fireEvent.click(await screen.findByRole('button', { name: 'Mark as reviewed' }))

    expect(await screen.findByText(/Reviewed by Sam Supervisor/)).toBeInTheDocument()
    expect(screen.getByText('Waiting for an admin')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/incidents/7/supervisor-review')
  })

  it("a different supervisor can read the report but can't review it", async () => {
    mockGet({ '/incidents/7': detail, '/incidents/7/activity': [] })
    renderAt('/reports/7', 'SUPERVISOR', { id: 99 })

    expect(await screen.findByText('Waiting for Sam Supervisor')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mark as reviewed' })).not.toBeInTheDocument()
  })

  it('admins can review before the supervisor, which skips the supervisor step', async () => {
    mockGet({ '/incidents/7': detail, '/incidents/7/activity': [] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: {
        ...detail,
        reviewStage: 'REVIEWED',
        reviewed: true,
        reviewedAt: '2026-12-18T16:00:00',
        reviewedBy: { id: 1, username: 'admin', fullName: 'System Administrator' },
      },
    })
    renderAt('/reports/7', 'ADMIN')

    const button = await screen.findByRole('button', { name: 'Mark as reviewed' })
    expect(button).toBeEnabled()
    expect(screen.getByText(/Reviewing now skips the supervisor step/)).toBeInTheDocument()
    fireEvent.click(button)

    expect(await screen.findByText('Not needed: an admin reviewed this report directly.')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/incidents/7/review')
  })

  it('admins can mark a report reviewed once the supervisor has', async () => {
    const afterSupervisor: IncidentDetail = {
      ...detail,
      reviewStage: 'AWAITING_ADMIN',
      supervisorReviewedBy: { id: SUPERVISOR_ID, username: 'supervisor', fullName: 'Sam Supervisor' },
      supervisorReviewedAt: '2026-12-18T15:00:00',
    }
    mockGet({ '/incidents/7': afterSupervisor, '/incidents/7/activity': [] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: {
        ...afterSupervisor,
        reviewStage: 'REVIEWED',
        reviewed: true,
        reviewedAt: '2026-12-18T16:00:00',
        reviewedBy: { id: 1, username: 'admin', fullName: 'System Administrator' },
      },
    })
    renderAt('/reports/7', 'ADMIN')

    fireEvent.click(await screen.findByRole('button', { name: 'Mark as reviewed' }))

    expect(await screen.findByText(/Reviewed by System Administrator/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Undo review' })).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/incidents/7/review')
  })
})
