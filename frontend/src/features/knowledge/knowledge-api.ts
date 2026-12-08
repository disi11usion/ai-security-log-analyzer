import { postWithCsrf, requestApi, writeWithCsrf } from '../../shared/api/http-client'

export const knowledgeKey = ['knowledge'] as const
const documents = '/knowledge/documents'

export type DocumentStatus = 'CHUNKED' | 'WITHDRAWN' | 'DELETED'
export type Visibility = 'SHARED' | 'RESTRICTED'

export interface KnowledgeDocument {
  id: string
  title: string
  source: string
  license: string
  visibility: Visibility
  status: DocumentStatus
  createdAt: string
  updatedAt: string
}

export interface KnowledgeVersion {
  id: string
  versionNumber: number
  contentType: 'MARKDOWN' | 'TEXT'
  characterCount: number
  chunkCount: number
  createdAt: string
}

interface Chunk {
  id: string
  chunkIndex: number
  content: string
  headingPath: string[]
  sourceStart: number
  sourceEnd: number
  characterCount: number
  chunkingStrategy: string
  strategyVersion: number
}

interface Page<T> {
  items: T[]
  page: number
  size: number
  hasNext: boolean
}

export interface UploadResult {
  documentId: string
  version: KnowledgeVersion
  duplicate: boolean
}

export const statusLabels: Record<DocumentStatus, string> = {
  CHUNKED: '已分块', WITHDRAWN: '已撤回', DELETED: '已删除',
}

export const visibilityLabels: Record<Visibility, string> = {
  SHARED: '共享', RESTRICTED: '仅管理员',
}

export const listDocuments = (page: number, signal: AbortSignal) =>
  requestApi<Page<KnowledgeDocument>>(`${documents}?page=${page}`, { signal })

export const getDocument = (id: string, signal: AbortSignal) =>
  requestApi<KnowledgeDocument>(`${documents}/${id}`, { signal })

export const listVersions = (id: string, page: number, signal: AbortSignal) =>
  requestApi<Page<KnowledgeVersion>>(`${documents}/${id}/versions?page=${page}`, { signal })

export const listChunks = (id: string, version: string, page: number, signal: AbortSignal) =>
  requestApi<Page<Chunk>>(`${documents}/${id}/versions/${version}/chunks?page=${page}&size=5`, { signal })

export const createDocument = (form: FormData) => postWithCsrf<UploadResult>(documents, { body: form })

export const uploadVersion = (id: string, form: FormData) =>
  postWithCsrf<UploadResult>(`${documents}/${id}/versions`, { body: form })

export const withdrawDocument = (id: string) => postWithCsrf<void>(`${documents}/${id}/withdraw`)

export const deleteDocument = (id: string) => writeWithCsrf<void>(`${documents}/${id}`, 'DELETE')
