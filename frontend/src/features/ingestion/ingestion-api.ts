import { request } from '../../shared/api/demo-client'

interface ImportResult {
  accepted: number
  duplicate: number
  alertsUpdated: number
}

// Fixed IDs make repeated imports of the same demonstration batch idempotent.
const sampleStart = Date.UTC(2026, 11, 6, 7)
const sampleEvents = Array.from({ length: 5 }, (_, index) => ({
  externalEventId: `ssh-${index + 1}`,
  eventTime: new Date(sampleStart + index * 5_000).toISOString(),
  sourceIp: '192.0.2.44',
}))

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

export interface NginxImportResult extends TextImportResult {
  duplicate: number
  preview: {
    eventTime: string
    sourceIp: string
    http: { method: string; path: string; status: number }
  }[]
}

export function importNginxText({ sourceKey, text }: { sourceKey: string; text: string }) {
  return request<NginxImportResult>(
    `/sources/${encodeURIComponent(sourceKey)}/nginx-text`,
    { method: 'POST', headers: { 'Content-Type': 'text/plain; charset=UTF-8' }, body: text },
  )
}
