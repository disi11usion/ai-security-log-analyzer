import { postWithCsrf, requestApi } from '../../shared/api/http-client'

export type AnalysisStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'SKIPPED'
export interface AnalysisSummary {
  id: string
  alertId: string
  status: AnalysisStatus
  reasonCode: string | null
  createdAt: string
  completedAt: string | null
  modelVersion: string
  promptVersion: string
  evidenceFingerprint: string
  triggerKind: 'AUTO' | 'MANUAL'
  policyVersion: number | null
  groupId: string | null
  memberCount: number
  parentId: string | null
}

interface Reference { alias: string; reason: string }

export interface AnalysisDetail {
  summary: AnalysisSummary
  evidence: {
    ruleCode: string
    signal?: { score: number; samples: number; revision: number; threshold: number }
    ruleSeverity: string
    hitCount: number
    sampled: boolean
    statistics?: {
      observedCount: number; omittedCount: number; samplingStrategy: string; samplingVersion: number
      minuteCounts: Record<string, number>; statusCounts: Record<string, number>; methodCounts: Record<string, number>
    } | null
    events: { alias: string; logId: string; time: string; statusClass: number | null }[]
  }
  result: {
    retrievalOutcome: string
    citations: {
      alias: string; sourceId: string; versionId: string; chunkId: string; sourceStart: number; sourceEnd: number
    }[]
    output: {
      summary: string; suspectedThreatType: string; assessedSeverity: string
      claims?: { observed: { alertHits: number; observedEvents: number; sampleSize: number; windowMinutes: number }
        hypothesis: { description: string; status: 'UNCONFIRMED' } } | null
      evidence: Reference[]; knowledgeReferences: Reference[]
      alternativeExplanations: string[]; falsePositiveConsiderations: string[]
      recommendedInvestigationSteps: string[]; recommendedMitigations: string[]; limitations: string[]
    }
  } | null
  unavailableKnowledgeAliases: string[]
}

export const analysisKey = ['alert-analysis']

export interface Decision {
  state: 'PENDING' | 'SKIPPED' | 'FAILED' | 'QUEUED'
  reason: string | null
  availableAt: string
  policyVersion: number
}

export function startAnalysis(alertId: string, requestId: string, parentId?: string) {
  const query = parentId ? '?parentId=' + encodeURIComponent(parentId) : ''
  return postWithCsrf<AnalysisSummary>(`/alerts/${alertId}/analyses${query}`, { headers: { 'Idempotency-Key': requestId } })
}

export function listAnalyses(alertId: string, page: number, signal: AbortSignal) {
  return requestApi<{ items: AnalysisSummary[]; hasNext: boolean; automation: Decision | null }>(`/alerts/${alertId}/analyses?page=${page}`, { signal })
}

export function getAnalysis(id: string, signal: AbortSignal) {
  return requestApi<AnalysisDetail>(`/analyses/${id}`, { signal })
}
