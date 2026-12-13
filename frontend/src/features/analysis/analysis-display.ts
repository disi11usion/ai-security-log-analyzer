import type { SecurityAlert } from '../alerts/alert-api'
import type { AnalysisSummary } from './analysis-api'

// A stale link must never silently target another alert.
export function resolveAlert<T extends Pick<SecurityAlert, 'id'>>(newestFirst: readonly T[], alertId?: string) {
  return alertId === undefined ? newestFirst[0] : newestFirst.find(row => row.id === alertId)
}

export function elapsedMilliseconds({ createdAt, completedAt }: Pick<AnalysisSummary, 'createdAt' | 'completedAt'>) {
  if (!completedAt) return null
  const duration = Date.parse(completedAt) - Date.parse(createdAt)
  return duration >= 0 ? duration : null
}
