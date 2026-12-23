import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { AuthContext, type AuthState } from '../auth/authState'
import { RequireAuth } from '../auth/RequireAuth'
import type { Role, User } from '../auth/types'
import type { ActivityItem, IncidentDetail } from '../incidents/types'
import { mockGet } from '../test/mockApi'
import { AccountPage } from './AccountPage'
import { AdminReferencePage } from './AdminReferencePage'
import { HomePage } from './HomePage'
import { ReportDetailPage } from './ReportDetailPage'
import { ReportsPage } from './ReportsPage'

const people = {
  sam: { id: 4, username: 'sam', fullName: 'Sam Supervisor' },
  olivia: { id: 2, username: 'olivia', fullName: 'Olivia Officer' },
  oscar: { id: 3, username: 'oscar', fullName: 'Oscar Officer' },
}

function makeUser(role: Role, overrides: Partial<User> = {}): User {
  const base = role === 'SUPERVISOR' ? people.sam : role === 'ADMIN' ? { id: 1, username: 'admin', fullName: 'Ada Admin' } : people.olivia
  return {
    ...base,
    email: `${base.username}@x.local`,
    role,
    active: true,
    supervisor: role === 'OFFICER' ? people.sam : null,
    mustChangePassword: false,
    ...overrides,
  }
}

function LocationProbe() {
  const location = useLocation()
  return <p data-testid="location">{location.pathname + location.search}</p>
}

function renderAt(url: string, user: User, updateUser = vi.fn()) {
  const auth: AuthState = { user, loading: false, login: vi.fn(), logout: vi.fn(), updateUser }
  render(
    <AuthContext.Provider value={auth}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/" element={<RequireAuth><HomePage /></RequireAuth>} />
          <Route path="/account" element={<RequireAuth><AccountPage /></RequireAuth>} />
          <Route path="/reports" element={<RequireAuth roles={['SUPERVISOR', 'ADMIN']}><ReportsPage scope="all" /></RequireAuth>} />
          <Route path="/my-reports" element={<RequireAuth><ReportsPage scope="mine" /></RequireAuth>} />
          <Route path="/reports/:id" element={<RequireAuth><ReportDetailPage /></RequireAuth>} />
          <Route path="/admin/reference" element={<RequireAuth roles={['ADMIN']}><AdminReferencePage /></RequireAuth>} />
        </Routes>
        <LocationProbe />
      </MemoryRouter>
    </AuthContext.Provider>,
  )
  return updateUser
}

const report: IncidentDetail = {
  id: 7,
  reference: 'IR-000007',
  title: 'Side gate unlocked',
  severity: 'HIGH',
  status: 'OPEN',
  type: 'Trespassing',
  location: 'Perimeter Fence',
  occurredAt: '2026-12-18T09:30:00',
  reportedAt: '2026-12-18T09:45:00',
  reportedBy: people.olivia,
  assignedTo: null,
  reviewStage: 'AWAITING_SUPERVISOR',
  requiresSupervisorReview: true,
  responsibleSupervisor: people.sam,
  supervisorReviewedBy: null,
  supervisorReviewedAt: null,
  reviewed: false,
  reviewedAt: null,
  reviewedBy: null,
  description: 'Padlock cut.',
  building: null,
  floor: null,
  reporterEmail: 'olivia@x.local',
  resolution: null,
  resolvedAt: null,
}

const timeline: ActivityItem[] = [
  { key: 'e-1', kind: 'EVENT', type: 'SUBMITTED', detail: null, body: null, actor: people.olivia, createdAt: '2026-12-18T09:45:00' },
  { key: 'e-2', kind: 'EVENT', type: 'ASSIGNED', detail: 'Oscar Officer', body: null, actor: people.sam, createdAt: '2026-12-18T10:00:00' },
  { key: 'c-1', kind: 'COMMENT', type: null, detail: null, body: 'Camera 7 has footage', actor: people.sam, createdAt: '2026-12-18T10:05:00' },
]

describe('Report work and activity', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('shows the timeline in plain words', async () => {
    mockGet({ '/incidents/7': report, '/incidents/7/activity': timeline })
    renderAt('/reports/7', makeUser('OFFICER'))

    expect(await screen.findByText('submitted the report')).toBeInTheDocument()
    expect(screen.getByText('assigned it to Oscar Officer')).toBeInTheDocument()
    expect(screen.getByText('Camera 7 has footage')).toBeInTheDocument()
  })

  it('anyone who can see the report can comment', async () => {
    mockGet({ '/incidents/7': report, '/incidents/7/activity': [] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: { key: 'c-9', kind: 'COMMENT', type: null, detail: null, body: 'Photos attached', actor: people.olivia, createdAt: '2026-12-18T11:00:00' },
    })
    renderAt('/reports/7', makeUser('OFFICER'))

    fireEvent.change(await screen.findByPlaceholderText('Add a comment…'), { target: { value: 'Photos attached' } })
    fireEvent.click(screen.getByRole('button', { name: 'Comment' }))

    expect(await screen.findByText('Photos attached')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/incidents/7/comments', { body: 'Photos attached' })
  })

  it('the author (not assigned) gets no work buttons', async () => {
    mockGet({ '/incidents/7': report, '/incidents/7/activity': [] })
    renderAt('/reports/7', makeUser('OFFICER'))

    await screen.findByText('Padlock cut.')
    expect(screen.queryByRole('button', { name: 'Start work' })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Assigned to')).not.toBeInTheDocument()
  })

  it('the assignee can start and resolve, which needs notes', async () => {
    const assigned = { ...report, assignedTo: people.oscar }
    mockGet({ '/incidents/7': assigned, '/incidents/7/activity': [] })
    const post = vi.spyOn(api, 'post')
      .mockResolvedValueOnce({ data: { ...assigned, status: 'IN_PROGRESS' } })
      .mockResolvedValueOnce({ data: { ...assigned, status: 'RESOLVED', resolution: 'Lock replaced', resolvedAt: '2026-12-18T12:00:00' } })
    renderAt('/reports/7', makeUser('OFFICER', { ...people.oscar }))

    fireEvent.click(await screen.findByRole('button', { name: 'Start work' }))
    await waitFor(() => expect(post).toHaveBeenCalledWith('/incidents/7/status', { status: 'IN_PROGRESS', resolution: undefined }))

    fireEvent.click(await screen.findByRole('button', { name: 'Resolve…' }))
    fireEvent.click(screen.getByRole('button', { name: 'Mark resolved' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Describe how it was resolved')

    fireEvent.change(screen.getByLabelText('How was it resolved?'), { target: { value: 'Lock replaced' } })
    fireEvent.click(screen.getByRole('button', { name: 'Mark resolved' }))

    await waitFor(() => expect(post).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Lock replaced')).toBeInTheDocument()
    expect(post).toHaveBeenLastCalledWith('/incidents/7/status', { status: 'RESOLVED', resolution: 'Lock replaced' })
    // closing is for supervisors/admins
    expect(screen.queryByRole('button', { name: 'Close' })).not.toBeInTheDocument()
  })

  it('a supervisor assigns the report', async () => {
    mockGet({ '/incidents/7': report, '/incidents/7/activity': [], '/users/assignable': [people.olivia, people.oscar] })
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { ...report, assignedTo: people.oscar } })
    renderAt('/reports/7', makeUser('SUPERVISOR'))

    const select = await screen.findByLabelText('Assigned to')
    await screen.findByRole('option', { name: 'Oscar Officer' })
    fireEvent.change(select, { target: { value: '3' } })

    await waitFor(() => expect(put).toHaveBeenCalledWith('/incidents/7/assignee', { assigneeId: 3 }))
  })
})

describe('Report list filters', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('dropdown filters go into the address bar and the request', async () => {
    const get = mockGet({ '/incidents': { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } })
    renderAt('/reports', makeUser('ADMIN'))
    await screen.findByText('No reports have been submitted yet.')

    fireEvent.change(screen.getByLabelText('Severity'), { target: { value: 'HIGH' } })

    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/reports?severity=HIGH'))
    await waitFor(() =>
      expect(get).toHaveBeenLastCalledWith('/incidents', { params: { page: 0, size: 20, severity: 'HIGH', review: 'ALL' } }),
    )
    expect(await screen.findByText('No reports match these filters.')).toBeInTheDocument()
  })

  it('search applies on submit, and clearing removes every filter', async () => {
    mockGet({ '/incidents': { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } })
    renderAt('/reports?status=OPEN', makeUser('ADMIN'))

    fireEvent.change(await screen.findByLabelText('Search reports'), { target: { value: 'gate' } })
    fireEvent.click(screen.getByRole('button', { name: 'Search' }))
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/reports?status=OPEN&q=gate'))

    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }))
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/reports$/))
  })

  it('My reports has an Assigned to me view', async () => {
    const get = mockGet({ '/incidents': { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } })
    renderAt('/my-reports', makeUser('OFFICER'))
    fireEvent.click(await screen.findByRole('tab', { name: 'Assigned to me' }))

    expect(await screen.findByText('Nothing is assigned to you.')).toBeInTheDocument()
    expect(get).toHaveBeenLastCalledWith('/incidents/assigned', { params: { page: 0, size: 20 } })
  })
})

describe('Home and dashboard', () => {
  beforeEach(() => vi.restoreAllMocks())

  const myStats = { submitted: 3, awaitingReview: 1, reviewed: 2, assignedOpen: 1, supervisorQueue: 4 }
  const dashboard = {
    from: '2026-11-19', to: '2026-12-18', total: 12, openWork: 5, awaitingSupervisor: 4, awaitingAdmin: 2,
    byLocation: [{ label: 'Lobby', count: 7 }, { label: 'Loading Dock', count: 5 }],
    byType: [{ label: 'Theft', count: 12 }],
    bySeverity: [{ label: 'LOW', count: 2 }, { label: 'MEDIUM', count: 6 }, { label: 'HIGH', count: 3 }, { label: 'CRITICAL', count: 1 }],
    byStatus: [],
    byHourOfDay: Array.from({ length: 24 }, (_, h) => ({ label: `${String(h).padStart(2, '0')}:00`, count: h === 9 ? 5 : 0 })),
    byDay: [{ label: '2026-12-18', count: 12 }],
  }

  it('officers see their own numbers and no dashboard', async () => {
    const get = mockGet({ '/stats/me': myStats })
    renderAt('/', makeUser('OFFICER'))

    expect(await screen.findByText("Reports you've submitted")).toBeInTheDocument()
    expect(screen.getByText('Waiting for review')).toBeInTheDocument()
    expect(get).not.toHaveBeenCalledWith('/stats/dashboard', expect.anything())
  })

  it('supervisors see their queue and the dashboard with a data table for each chart', async () => {
    mockGet({ '/stats/me': myStats, '/stats/dashboard': dashboard })
    renderAt('/', makeUser('SUPERVISOR'))

    expect(await screen.findByText('Waiting for your review')).toBeInTheDocument()
    expect(await screen.findByText('Reports in this period')).toBeInTheDocument()
    const byLocation = screen.getByRole('region', { name: 'By location' })
    expect(within(byLocation).getByText('Lobby')).toBeInTheDocument()
    expect(within(byLocation).getByText('7')).toBeInTheDocument()
    expect(screen.getAllByText('View data').length).toBeGreaterThanOrEqual(5)
  })

  it('the date presets reload the dashboard', async () => {
    const get = mockGet({ '/stats/me': myStats, '/stats/dashboard': dashboard })
    renderAt('/', makeUser('ADMIN'))
    await screen.findByText('Reports in this period')

    fireEvent.click(screen.getByRole('button', { name: '7 days' }))

    await waitFor(() => {
      const calls = get.mock.calls.filter(([url]) => url === '/stats/dashboard')
      expect(calls.length).toBeGreaterThanOrEqual(2)
    })
  })
})

describe('Account', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('a temporary password sends the user to choose their own first', async () => {
    const updateUser = renderAt('/', makeUser('OFFICER', { mustChangePassword: true }))

    expect(await screen.findByText('Choose your password')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/account')
    expect(screen.queryByRole('link', { name: 'My reports' })).not.toBeInTheDocument()

    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: makeUser('OFFICER') })
    fireEvent.change(screen.getByLabelText('Temporary password'), { target: { value: 'temp-pass-1' } })
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'my-new-pass-1' } })
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'my-new-pass-1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Set my password' }))

    await waitFor(() => expect(updateUser).toHaveBeenCalled())
    expect(post).toHaveBeenCalledWith('/auth/change-password', { currentPassword: 'temp-pass-1', newPassword: 'my-new-pass-1' })
  })

  it('checks the new passwords match', async () => {
    const post = vi.spyOn(api, 'post')
    renderAt('/account', makeUser('OFFICER'))

    fireEvent.change(screen.getByLabelText('Current password'), { target: { value: 'old-pass-1' } })
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'new-pass-1' } })
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'different-1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Change password' }))

    expect(screen.getByText("Passwords don't match")).toBeInTheDocument()
    expect(post).not.toHaveBeenCalled()
  })
})

describe('Locations & types admin', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('adds and retires a location', async () => {
    mockGet({
      '/reference/locations': [{ id: 1, name: 'Lobby', building: 'Building A', floor: 'G', active: true }],
      '/reference/incident-types': [{ id: 5, name: 'Theft', description: 'Stolen', active: true }],
    })
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: { id: 9, name: 'Roof', building: null, floor: null, active: true } })
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { id: 1, name: 'Lobby', building: 'Building A', floor: 'G', active: false } })
    renderAt('/admin/reference', makeUser('ADMIN'))

    fireEvent.change(await screen.findByLabelText('New location name'), { target: { value: 'Roof' } })
    fireEvent.click(screen.getAllByRole('button', { name: 'Add' })[0])
    expect(await screen.findByText('Roof')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/reference/locations', { name: 'Roof', building: '', floor: '' })

    fireEvent.click(screen.getAllByRole('button', { name: 'Retire' })[0])
    expect(await screen.findByText('Retired')).toBeInTheDocument()
    expect(put).toHaveBeenCalledWith('/reference/locations/1', { name: 'Lobby', building: 'Building A', floor: 'G', active: false })
  })

  it('is admin only', () => {
    renderAt('/admin/reference', makeUser('SUPERVISOR'))
    expect(screen.getByText('Access denied')).toBeInTheDocument()
  })
})
