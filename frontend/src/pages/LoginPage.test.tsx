import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthContext, type AuthState } from '../auth/authState'
import { LoginPage } from './LoginPage'

function renderLogin(login: AuthState['login']) {
  const auth: AuthState = { user: null, loading: false, login, logout: vi.fn(), updateUser: vi.fn() }
  return render(
    <AuthContext.Provider value={auth}>
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<p>Home page</p>} />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

function fillAndSubmit(username: string, password: string) {
  fireEvent.change(screen.getByLabelText('Username'), { target: { value: username } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('LoginPage', () => {
  beforeEach(() => vi.clearAllMocks())

  it('disables the button until both fields are filled', () => {
    renderLogin(vi.fn())
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeDisabled()
  })

  it('toggles password visibility', () => {
    renderLogin(vi.fn())
    const passwordInput = screen.getByLabelText('Password')
    expect(passwordInput).toHaveAttribute('type', 'password')

    fireEvent.click(screen.getByRole('button', { name: 'Show password' }))
    expect(passwordInput).toHaveAttribute('type', 'text')

    fireEvent.click(screen.getByRole('button', { name: 'Hide password' }))
    expect(passwordInput).toHaveAttribute('type', 'password')
  })

  it('logs in and goes to the home page', async () => {
    const login = vi.fn().mockResolvedValue(undefined)
    renderLogin(login)

    fillAndSubmit(' admin ', 'secret-password')

    await waitFor(() => expect(screen.getByText('Home page')).toBeInTheDocument())
    expect(login).toHaveBeenCalledWith('admin', 'secret-password')
  })

  it('shows an error when login fails', async () => {
    const login = vi.fn().mockRejectedValue(new Error('401'))
    renderLogin(login)

    fillAndSubmit('admin', 'wrong')

    expect(await screen.findByRole('alert')).toHaveTextContent('Login failed')
  })
})
