import { createContext, useContext } from 'react'
import type { User } from './types'

export interface AuthState {
  user: User | null
  /** true while checking a saved token on page load */
  loading: boolean
  login: (username: string, password: string) => Promise<void>
  logout: () => void
  /** replace the signed-in user's details (e.g. after changing their password) */
  updateUser: (user: User) => void
}

export const AuthContext = createContext<AuthState | null>(null)

/** Use inside any component: const { user, login, logout } = useAuth() */
export function useAuth(): AuthState {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used inside <AuthProvider>')
  }
  return context
}
