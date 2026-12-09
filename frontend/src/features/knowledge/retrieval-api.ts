import { postWithCsrf, requestApi } from '../../shared/api/http-client'

export type Category = 'ACADEMIC' | 'STANDARD' | 'PLAYBOOK' | 'CUSTOM'
export const categoryLabels: Record<Category, string> = {
  ACADEMIC: '学术论文', STANDARD: '技术指南', PLAYBOOK: '调查手册', CUSTOM: '其他资料',
}

interface SearchHit {
  sourceId: string
  category: Category
  documentId: string
  versionId: string
  chunkId: string
  indexId: string
  title: string
  versionNumber: number
  source: string
  license: string
  headingPath: string[]
  content: string
  sourceStart: number
  sourceEnd: number
  distance: number
}

type Outcome = 'FOUND' | 'NO_MATCHES' | 'NO_ACTIVE_INDEX' | 'SPACE_CHANGED' | 'EMBEDDING_DISABLED' | 'BUDGET_DENIED' | 'DEPENDENCY_UNAVAILABLE'

export interface SearchResult {
  outcome: Outcome
  space: { provider: string; model: string; dimensions: number } | null
  items: SearchHit[]
}

export interface IndexJob {
  id: string
  status: 'PENDING' | 'INDEXING' | 'READY' | 'FAILED'
  failureCode: string | null
  chunkCount: number
  processed: number
}

export function searchKnowledge(query: string, category: Category | '', topK: number) {
  return postWithCsrf<SearchResult>('/knowledge/search', {
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ query, category: category || null, topK }),
  })
}

export const reindexVersion = (document: string, version: string) =>
  postWithCsrf<IndexJob>(`/knowledge/documents/${document}/versions/${version}/reindex`)

export const getIndexJob = (id: string, signal: AbortSignal) =>
  requestApi<IndexJob>(`/knowledge/index-jobs/${id}`, { signal })
