import { request } from '../../shared/api/demo-client'

export interface SecurityAlert {
  id: string
  sourceKey: string
  sourceIp: string
  ruleCode: string
  windowStart: string
  hitCount: number
}

interface AlertDetails {
  alert: SecurityAlert
  evidence: { id: string; externalEventId: string | null; eventTime: string }[]
}

export const listAlerts = (signal: AbortSignal) => request<SecurityAlert[]>('/alerts', { signal })

export const getAlert = (id: string, signal: AbortSignal) =>
  request<AlertDetails>(`/alerts/${encodeURIComponent(id)}`, { signal })
