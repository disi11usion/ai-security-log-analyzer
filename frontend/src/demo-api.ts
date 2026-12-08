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

interface ImportResult {
  accepted: number
  duplicate: number
  alertsUpdated: number
}

const apiRoot = '/api/v1/demo'

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(apiRoot + path, init)
  } catch (error) {
    if (init?.signal?.aborted) throw error
    throw new Error('无法连接后端，请确认 Spring Boot 已启动。')
  }

  if (!response.ok) {
    if (response.status >= 500) throw new Error('后端暂不可用，请检查 Spring Boot 和数据库。')
    if (response.status === 404) throw new Error('未找到该资源，请刷新告警列表。')
    if (response.status === 413) throw new Error('日志文本最多 100 行、64 KiB。')
    throw new Error(`请求失败（HTTP ${response.status}），请重试。`)
  }
  return response.json() as Promise<T>
}

// Fixed IDs make repeated imports of the same demonstration batch idempotent.
const sampleStart = Date.UTC(2026, 11, 6, 7)
const sampleEvents = Array.from({ length: 5 }, (_, index) => ({
  externalEventId: `ssh-${index + 1}`,
  eventTime: new Date(sampleStart + index * 5_000).toISOString(),
  sourceIp: '192.0.2.44',
}))

export const listAlerts = (signal: AbortSignal) => request<SecurityAlert[]>('/alerts', { signal })

export const getAlert = (id: string, signal: AbortSignal) =>
  request<AlertDetails>(`/alerts/${encodeURIComponent(id)}`, { signal })

export const importSample = () =>
  request<ImportResult>('/sources/ssh-sample/ssh-failures', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ events: sampleEvents }),
  })

export interface SshTextInput {
  sourceKey: string
  year: string
  zone: string
  text: string
}

interface TextImportResult {
  total: number
  accepted: number
  rejected: number
  alertsUpdated: number
  errors: { line: number; reason: string }[]
}

export function importSshText(input: SshTextInput) {
  const parameters = new URLSearchParams()
  if (input.year) parameters.set('year', input.year)
  if (input.zone) parameters.set('zone', input.zone)

  return request<TextImportResult>(
    `/sources/${encodeURIComponent(input.sourceKey)}/ssh-text?${parameters}`,
    { method: 'POST', headers: { 'Content-Type': 'text/plain; charset=UTF-8' }, body: input.text },
  )
}
