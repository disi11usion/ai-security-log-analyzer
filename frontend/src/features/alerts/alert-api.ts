import { request } from '../../shared/api/demo-client'

export interface SecurityAlert {
  id: string
  sourceKey: string
  sourceIp: string | null
  signal?: {
    resultId: string; revision: number; samples: number; mean: number; deviation: number
    score: number; threshold: number; algorithm: string; policyVersion: string; rule: DetectionRule
  }
  ruleCode: string
  windowStart: string
  hitCount: number
}

export interface DetectionRule {
  code: string
  name: string
  severity: 'HIGH' | 'MEDIUM'
  windowMinutes: number
  threshold: number
}

interface AlertDetails {
  alert: SecurityAlert
  evidence: {
    id: string; externalEventId: string | null; eventTime: string
    httpMethod?: string; httpStatus?: number; requestPath?: string
  }[]
  page: number
  size: number
  hasNext: boolean
}

export const listAlerts = (signal: AbortSignal) => request<SecurityAlert[]>('/alerts', { signal })

export const listDetectionRules = (signal: AbortSignal) => request<DetectionRule[]>('/rules', { signal })

export const getAlert = (id: string, page: number, signal: AbortSignal) =>
  request<AlertDetails>(`/alerts/${encodeURIComponent(id)}?page=${page}`, { signal })
