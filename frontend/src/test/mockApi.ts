import { vi } from 'vitest'
import { api } from '../api/client'

/**
 * Answers api.get by URL: mockGet({ '/incidents/7': detail, '/incidents/7/activity': [] }).
 * Exact URLs win; otherwise the first key the URL starts with. Unknown URLs get an empty list.
 */
export function mockGet(routes: Record<string, unknown>) {
  return vi.spyOn(api, 'get').mockImplementation((url: string) => {
    if (url in routes) return Promise.resolve({ data: routes[url] })
    const prefix = Object.keys(routes)
      .sort((a, b) => b.length - a.length)
      .find((key) => url.startsWith(key))
    return Promise.resolve({ data: prefix ? routes[prefix] : [] })
  })
}
