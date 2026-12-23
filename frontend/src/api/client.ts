import axios from 'axios'

const TOKEN_KEY = 'irs.token'

/** Where the login token is kept between page reloads. */
export const tokenStorage = {
  get: (): string | null => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

/**
 * One shared HTTP client for the whole app.
 * baseURL "/api" goes to the Vite dev server, which forwards it to Spring Boot on :8080
 * (see the proxy in vite.config.ts), so the browser never needs CORS during development.
 */
export const api = axios.create({ baseURL: '/api' })

// Before every request: attach "Authorization: Bearer <token>" if we have one
api.interceptors.request.use((config) => {
  const token = tokenStorage.get()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// After every response: a 401 on a protected call means the token expired or is invalid
let onUnauthorized: (() => void) | null = null
export function setUnauthorizedHandler(handler: (() => void) | null) {
  onUnauthorized = handler
}

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const isLoginCall = error.config?.url?.endsWith('/auth/login')
    if (error.response?.status === 401 && !isLoginCall) {
      onUnauthorized?.()
    }
    return Promise.reject(error)
  },
)

/**
 * Pulls per-field validation messages out of a 400 response
 * ({ detail: "Validation failed", errors: { email: "must be a well-formed email address" } }).
 */
export function fieldErrors(error: unknown): Record<string, string> {
  if (axios.isAxiosError(error) && error.response?.status === 400) {
    const errors = error.response.data?.errors
    if (errors && typeof errors === 'object') return errors as Record<string, string>
  }
  return {}
}

/** Pulls a readable message out of the backend's error JSON ({ detail: "..." }). */
export function errorMessage(error: unknown, fallback = 'Something went wrong'): string {
  if (axios.isAxiosError(error)) {
    if (!error.response) return 'Cannot reach the server. Is the backend running on port 8080?'
    const detail = error.response.data?.detail
    if (typeof detail === 'string') return detail
  }
  return fallback
}
