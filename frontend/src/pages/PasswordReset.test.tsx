import { fireEvent, render, screen } from '@testing-library/react'
import { AxiosError, AxiosHeaders } from 'axios'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { ForgotPasswordPage } from './ForgotPasswordPage'
import { ResetPasswordPage } from './ResetPasswordPage'

function LoginStub() {
  const state = useLocation().state as { passwordReset?: boolean } | null
  return <p>Login page{state?.passwordReset ? ' (reset done)' : ''}</p>
}

function renderAt(url: string) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/login" element={<LoginStub />} />
      </Routes>
    </MemoryRouter>,
  )
}

function badRequest(data: unknown) {
  const headers = new AxiosHeaders()
  return new AxiosError('Bad Request', 'ERR_BAD_REQUEST', { headers }, null, {
    status: 400, statusText: 'Bad Request', data, headers, config: { headers },
  })
}

describe('ForgotPasswordPage', () => {
  beforeEach(() => vi.restoreAllMocks())

  it('sends the email and shows a neutral confirmation', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ status: 202 })
    renderAt('/forgot-password')

    fireEvent.change(screen.getByLabelText('Email'), { target: { value: ' officer1@incidents.local ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(await screen.findByRole('status')).toHaveTextContent('If an account exists for officer1@incidents.local')
    expect(post).toHaveBeenCalledWith('/auth/forgot-password', { email: 'officer1@incidents.local' })
  })

  it('rejects an invalid email without calling the API', () => {
    const post = vi.spyOn(api, 'post')
    renderAt('/forgot-password')

    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'nope' } })
    fireEvent.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Enter a valid email address')
    expect(post).not.toHaveBeenCalled()
  })
})

describe('ResetPasswordPage', () => {
  beforeEach(() => vi.restoreAllMocks())

  function fill(password: string, confirm: string) {
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: password } })
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: confirm } })
    fireEvent.click(screen.getByRole('button', { name: 'Set new password' }))
  }

  it('explains when the link has no token', () => {
    renderAt('/reset-password')
    expect(screen.getByRole('alert')).toHaveTextContent('This reset link is incomplete')
    expect(screen.getByRole('link', { name: 'Request a new link' })).toBeInTheDocument()
  })

  it('requires matching passwords of at least 8 characters', () => {
    const post = vi.spyOn(api, 'post')
    renderAt('/reset-password?token=abc')

    fill('short', 'short')
    expect(screen.getByRole('alert')).toHaveTextContent('at least 8 characters')

    fill('long-enough-1', 'long-enough-2')
    expect(screen.getByRole('alert')).toHaveTextContent("Passwords don't match")
    expect(post).not.toHaveBeenCalled()
  })

  it('sets the password and returns to sign in', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ status: 204 })
    renderAt('/reset-password?token=abc123')

    fill('brand-new-pass', 'brand-new-pass')

    expect(await screen.findByText('Login page (reset done)')).toBeInTheDocument()
    expect(post).toHaveBeenCalledWith('/auth/reset-password', { token: 'abc123', newPassword: 'brand-new-pass' })
  })

  it('shows the backend message for an expired or used link', async () => {
    vi.spyOn(api, 'post').mockRejectedValue(
      badRequest({ detail: 'This reset link is invalid or has expired. Please request a new one.' }),
    )
    renderAt('/reset-password?token=old')

    fill('brand-new-pass', 'brand-new-pass')

    expect(await screen.findByRole('alert')).toHaveTextContent('invalid or has expired')
    expect(screen.getByRole('link', { name: 'Request a new link' })).toBeInTheDocument()
  })
})
