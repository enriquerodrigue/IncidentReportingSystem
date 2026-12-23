import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { AxiosError, AxiosHeaders } from 'axios'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { AuthContext, type AuthState } from '../auth/authState'
import { RequireAuth } from '../auth/RequireAuth'
import type { User } from '../auth/types'
import { AdminUsersPage } from './AdminUsersPage'

const admin: User = {
  id: 1, username: 'admin', email: 'admin@incidents.local', fullName: 'System Administrator', role: 'ADMIN', active: true, supervisor: null,
}
const supervisor: User = {
  id: 4, username: 'super1', email: 'super1@incidents.local', fullName: 'Sam Supervisor', role: 'SUPERVISOR', active: true, supervisor: null,
}
const officer: User = {
  id: 2, username: 'officer1', email: 'officer1@incidents.local', fullName: 'Test Officer', role: 'OFFICER', active: true, supervisor: null,
}

function renderAt(user: User) {
  const auth: AuthState = { user, loading: false, login: vi.fn(), logout: vi.fn(), updateUser: vi.fn() }
  return render(
    <AuthContext.Provider value={auth}>
      <MemoryRouter initialEntries={['/admin/users']}>
        <Routes>
          <Route
            path="/admin/users"
            element={
              <RequireAuth roles={['ADMIN']}>
                <AdminUsersPage />
              </RequireAuth>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

function type(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } })
}

describe('AdminUsersPage', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('blocks non-admins', () => {
    const get = vi.spyOn(api, 'get')
    renderAt(officer)

    expect(screen.getByText('Access denied')).toBeInTheDocument()
    expect(get).not.toHaveBeenCalled()
  })

  it('lists existing accounts for admins', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, officer] })
    renderAt(admin)

    expect(await screen.findByText(/officer1 · officer1@incidents\.local/)).toBeInTheDocument()
    expect(screen.getByText('Accounts (2)')).toBeInTheDocument()
  })

  it('shows validation errors before calling the API', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin] })
    const post = vi.spyOn(api, 'post')
    renderAt(admin)

    type('Username', 'ab')
    type('Email', 'not-an-email')
    type('Temporary password', 'short')
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByText('Must be 3–50 characters')).toBeInTheDocument()
    expect(screen.getByText('Enter a valid email address')).toBeInTheDocument()
    expect(screen.getByText('Must be at least 8 characters')).toBeInTheDocument()
    expect(post).not.toHaveBeenCalled()
  })

  it('creates an account and refreshes the list', async () => {
    const created: User = {
      id: 3, username: 'sup1', email: 'sup1@incidents.local', fullName: 'Sam Supervisor', role: 'SUPERVISOR', active: true, supervisor: null,
    }
    const get = vi.spyOn(api, 'get')
      .mockResolvedValueOnce({ data: [admin] })
      .mockResolvedValueOnce({ data: [admin, created] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: created })
    renderAt(admin)
    await screen.findByText('Accounts (1)')

    type('Username', 'sup1')
    type('Full name', 'Sam Supervisor')
    type('Email', 'sup1@incidents.local')
    type('Temporary password', 'a-strong-password')
    fireEvent.change(screen.getByLabelText('Role'), { target: { value: 'SUPERVISOR' } })
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Account created for Sam Supervisor')
    expect(post).toHaveBeenCalledWith('/auth/register', {
      username: 'sup1',
      fullName: 'Sam Supervisor',
      email: 'sup1@incidents.local',
      password: 'a-strong-password',
      role: 'SUPERVISOR',
      supervisorId: null,
    })
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Accounts (2)')).toBeInTheDocument()
    expect(screen.getByLabelText('Username')).toHaveValue('')
  })

  it('creates an officer under a chosen supervisor', async () => {
    const created: User = { ...officer, id: 9, username: 'newofficer', supervisor: { id: 4, username: 'super1', fullName: 'Sam Supervisor' } }
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, supervisor] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: created })
    renderAt(admin)
    await screen.findByText('Accounts (2)')

    type('Username', 'newofficer')
    type('Full name', 'Test Officer')
    type('Email', 'newofficer@incidents.local')
    type('Temporary password', 'a-strong-password')
    fireEvent.change(screen.getByLabelText('Supervisor'), { target: { value: '4' } })
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('status')).toHaveTextContent('reporting to Sam Supervisor')
    expect(post).toHaveBeenCalledWith('/auth/register', expect.objectContaining({ role: 'OFFICER', supervisorId: 4 }))
  })

  it('warns about officers without a supervisor and lets the admin assign one', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, officer, supervisor] })
    const put = vi.spyOn(api, 'put').mockResolvedValue({
      data: { ...officer, supervisor: { id: 4, username: 'super1', fullName: 'Sam Supervisor' } },
    })
    renderAt(admin)

    expect(await screen.findByText(/1 officer has no/)).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Supervisor for Test Officer'), { target: { value: '4' } })

    expect(await screen.findByText('Now reports to Sam Supervisor')).toBeInTheDocument()
    expect(put).toHaveBeenCalledWith('/users/2/supervisor', { supervisorId: 4 })
    expect(screen.queryByText(/1 officer has no/)).not.toBeInTheDocument()
  })

  it('admins can disable an account, but not their own', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, officer] })
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { ...officer, active: false } })
    renderAt(admin)
    await screen.findByText('Accounts (2)')

    // only one Disable button: the admin's own row has none
    const disable = screen.getAllByRole('button', { name: 'Disable' })
    expect(disable).toHaveLength(1)
    fireEvent.click(disable[0])

    expect(await screen.findByText('Account disabled')).toBeInTheDocument()
    expect(put).toHaveBeenCalledWith('/users/2/active', { active: false })
    expect(screen.getByLabelText('Role for System Administrator')).toBeDisabled()
  })

  it("shows the server's reason when a change is refused", async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, supervisor] })
    vi.spyOn(api, 'put').mockRejectedValue(
      conflict('Sam Supervisor supervises 2 officers. Assign them to another supervisor before changing the role of this account.'),
    )
    renderAt(admin)
    await screen.findByText('Accounts (2)')

    fireEvent.change(screen.getByLabelText('Role for Sam Supervisor'), { target: { value: 'OFFICER' } })

    expect(await screen.findByText(/supervises 2 officers/)).toBeInTheDocument()
  })

  it('sends a reset link', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [admin, officer] })
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: undefined })
    renderAt(admin)
    await screen.findByText('Accounts (2)')

    fireEvent.click(screen.getAllByRole('button', { name: 'Send reset link' })[1])

    expect(await screen.findByText('Reset link sent to officer1@incidents.local')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/users/2/password-reset')
  })
})

function conflict(detail: string) {
  const headers = new AxiosHeaders()
  return new AxiosError('Conflict', 'ERR_BAD_REQUEST', { headers }, null, {
    status: 409, statusText: 'Conflict', data: { detail }, headers, config: { headers },
  })
}
