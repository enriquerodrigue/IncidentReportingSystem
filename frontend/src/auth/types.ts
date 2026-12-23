// Shapes of the JSON the backend's /api/auth endpoints return (see AuthResponse / UserResponse in Java)

export type Role = 'OFFICER' | 'SUPERVISOR' | 'ADMIN'

export interface User {
  id: number
  username: string
  email: string
  fullName: string
  role: Role
  active: boolean
  /** Officers only: who reviews their reports first. null if not assigned. */
  supervisor: { id: number; username: string; fullName: string } | null
  /** true until the user replaces the temporary password an admin gave them */
  mustChangePassword?: boolean
}

export interface LoginResponse {
  token: string
  tokenType: string
  expiresInSeconds: number
  user: User
}
