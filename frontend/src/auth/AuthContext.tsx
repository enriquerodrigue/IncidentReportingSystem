import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, setUnauthorizedHandler, tokenStorage } from '../api/client'
import { AuthContext, type AuthState } from './authState'
import type { LoginResponse, User } from './types'

/**
 * Holds "who is logged in" for the whole app.
 * On page load, if a token is saved, it asks the backend /auth/me to confirm it is still valid.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(() => tokenStorage.get() !== null)

  const logout = useCallback(() => {
    tokenStorage.clear()
    setUser(null)
  }, [])

  // Any 401 from the API logs the user out (expired or revoked token)
  useEffect(() => {
    setUnauthorizedHandler(logout)
    return () => setUnauthorizedHandler(null)
  }, [logout])

  // Restore the session after a page refresh
  useEffect(() => {
    if (!tokenStorage.get()) return
    api
      .get<User>('/auth/me')
      .then((response) => setUser(response.data))
      .catch(() => logout())
      .finally(() => setLoading(false))
  }, [logout])

  const login = useCallback(async (username: string, password: string) => {
    const response = await api.post<LoginResponse>('/auth/login', { username, password })
    tokenStorage.set(response.data.token)
    setUser(response.data.user)
  }, [])

  const updateUser = useCallback((next: User) => setUser(next), [])

  const value = useMemo<AuthState>(
    () => ({ user, loading, login, logout, updateUser }),
    [user, loading, login, logout, updateUser],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
