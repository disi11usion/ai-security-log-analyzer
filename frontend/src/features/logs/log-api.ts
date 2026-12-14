import { request } from '../../shared/api/demo-client'

export const logExplorerKey = ['log-explorer'] as const
export const eventTypes = { AUTH_FAILURE: '认证失败', AUTH_SUCCESS: '认证成功', HTTP_REQUEST: 'HTTP 请求' } as const

export interface LogEntry {
  id: string
  sourceKey: string
  sourceIp: string
  eventType: keyof typeof eventTypes
  eventTime: string
  detectionStatus: 'PENDING' | 'COUNTED' | 'TOO_LATE' | 'FUTURE_EVENT_TIME'
  ingestedAt: string
  externalEventId: string | null
  httpMethod?: string
  httpStatus?: number
  requestPath?: string
}

export interface LogFilters {
  sourceKey: string
  sourceIp: string
  eventType: string
  httpMethod: string
  httpStatus: string
  requestPath: string
  from: string
  to: string
}

interface LogPage {
  items: LogEntry[]
  page: number
  size: number
  hasNext: boolean
}

export function listLogs(filters: LogFilters, page: number, size: number, signal: AbortSignal) {
  const query = new URLSearchParams({ page: String(page), size: String(size) })
  for (const [key, value] of Object.entries(filters)) {
    if (value) query.set(key, key === 'from' || key === 'to' ? `${value}Z` : value)
  }
  return request<LogPage>(`/logs?${query}`, { signal })
}

export const listLogSources = (signal: AbortSignal) =>
  request<{ id: string; sourceKey: string }[]>('/log-sources', { signal })

export const getLog = (id: string, signal: AbortSignal) =>
  request<LogEntry>(`/logs/${encodeURIComponent(id)}`, { signal })
