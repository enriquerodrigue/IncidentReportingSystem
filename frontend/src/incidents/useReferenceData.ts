import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { IncidentTypeOption, LocationOption } from './types'

/** Locations and incident types for dropdowns. includeInactive only takes effect for admins (the server decides). */
export function useReferenceData(includeInactive = false) {
  const [locations, setLocations] = useState<LocationOption[]>([])
  const [types, setTypes] = useState<IncidentTypeOption[]>([])
  const [error, setError] = useState(false)

  useEffect(() => {
    let cancelled = false
    const params = includeInactive ? { includeInactive: true } : undefined
    Promise.all([
      api.get<LocationOption[]>('/reference/locations', { params }),
      api.get<IncidentTypeOption[]>('/reference/incident-types', { params }),
    ])
      .then(([l, t]) => {
        if (cancelled) return
        setLocations(l.data)
        setTypes(t.data)
      })
      .catch(() => {
        if (!cancelled) setError(true)
      })
    return () => {
      cancelled = true
    }
  }, [includeInactive])

  return { locations, types, error }
}
