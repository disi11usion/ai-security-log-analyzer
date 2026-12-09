import { Button, Spinner } from '@heroui/react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { knowledgeKey } from './knowledge-api'
import { categoryLabels, getIndexJob, reindexVersion, searchKnowledge, type Category, type SearchResult, type SearchMode } from './retrieval-api'

const outcomeLabels: Record<SearchResult['outcome'], string> = {
  FOUND: '已找到候选片段',
  NO_MATCHES: '所选范围没有匹配片段。',
  LOW_RELEVANCE: '找到候选，但未达到当前相关性门槛。',
  NO_ACTIVE_INDEX: '当前没有你可检索的已发布索引。',
  SPACE_CHANGED: '模型空间已切换，请重新搜索。',
  EMBEDDING_DISABLED: '当前向量模型未启用。',
  BUDGET_DENIED: '本次请求未取得向量调用预算。',
  DEPENDENCY_UNAVAILABLE: '向量模型暂不可用。',
}

export function KnowledgeSearch() {
  const [query, setQuery] = useState('')
  const [mode, setMode] = useState<SearchMode>('HYBRID')
  const [topK, setTopK] = useState(5)
  const [category, setCategory] = useState<Category | ''>('')
  const search = useMutation({ mutationFn: () => searchKnowledge(query.trim(), category, topK, mode) })
  const result = search.data

  return (
    <details className="text-import">
      <summary>检索知识片段</summary>
      <form className="text-import-form" onSubmit={event => {
        event.preventDefault()
        if (query.trim() && !search.isPending) search.mutate()
      }}>
        <p className="muted">混合模式使用本地词项向量、全文检索和中英文术语映射。映射覆盖词典中的术语。</p>
        <label>查询<textarea aria-label="查询" value={query} onChange={event => setQuery(event.target.value)} required maxLength={2000} rows={2} /></label>
        <label>语料类别
          <select aria-label="语料类别" value={category} onChange={event => setCategory(event.target.value as Category | '')}>
            <option value="">全部</option>
            {Object.entries(categoryLabels).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
          </select>
        </label>
        <label>检索模式
          <select aria-label="检索模式" value={mode} onChange={event => setMode(event.target.value as SearchMode)}>
            <option value="HYBRID">混合检索</option>
            <option value="LEXICAL">全文检索</option>
            <option value="VECTOR">向量检索</option>
          </select>
        </label>
        <label>候选数
          <select aria-label="候选数" value={topK} onChange={event => setTopK(Number(event.target.value))}>
            {[1, 3, 5, 10].map(k => <option key={k}>{k}</option>)}
          </select>
        </label>
        <Button type="submit" isPending={search.isPending} isDisabled={!query.trim()}>检索</Button>
        {search.isError && <p role="alert" className="notice error">{search.error.message}</p>}
        {result && (
          <section aria-label="知识检索结果">
            <p role="status">{outcomeLabels[result.outcome]}{result.items.length > 0 && `（${result.items.length} 条）`}</p>
            {result.space && <p className="muted">{result.mode} · {result.space.model} · {result.space.dimensions} 维</p>}
            <ol className="knowledge-chunks">
              {result.items.map(hit => (
                <li key={hit.chunkId}>
                  <h4>{hit.title}</h4>
                  <p className="muted">{hit.sourceId} · 版本 {hit.versionNumber} · {categoryLabels[hit.category]}{hit.distance != null && ` · 距离 ${hit.distance.toFixed(3)}`}
                  {hit.ranking?.lexicalRank != null && ` · 全文排名 ${hit.ranking.lexicalRank}`}
                  {hit.ranking?.fusionScore != null && ` · RRF ${hit.ranking.fusionScore.toFixed(4)}`}</p>
                  {hit.headingPath.length > 0 && <p>{hit.headingPath.join(' / ')}</p>}
                  <p className="muted">{hit.source} · {hit.license} · [{hit.sourceStart}, {hit.sourceEnd})</p>
                  <pre>{hit.content}</pre>
                </li>
              ))}
            </ol>
          </section>
        )}
      </form>
    </details>
  )
}

export function IndexVersion({ documentId, versionId }: { documentId: string; versionId: string }) {
  const [jobId, setJobId] = useState('')
  const trigger = useMutation({
    mutationFn: () => reindexVersion(documentId, versionId),
    onSuccess: job => setJobId(job.id),
  })
  const status = useQuery({
    queryKey: [...knowledgeKey, 'index-job', jobId],
    queryFn: ({ signal }) => getIndexJob(jobId, signal),
    enabled: jobId !== '',
    refetchInterval: query => query.state.status === 'error' || query.state.data?.status === 'READY' || query.state.data?.status === 'FAILED'
      ? false : 750,
  })
  const job = status.data
  const running = job?.status === 'PENDING' || job?.status === 'INDEXING'
  return (
    <div className="flex flex-wrap items-center gap-2">
      <Button variant="outline" size="sm" onPress={async () => {
        await trigger.mutateAsync().catch(() => undefined)
        if (jobId) void status.refetch()
      }} isPending={trigger.isPending} isDisabled={running && !status.isError}>构建检索索引</Button>
      {running && <Spinner size="sm" aria-label="正在构建索引" />}
      {job && <span role="status">
        {{ PENDING: '等待索引', INDEXING: '构建中', READY: '检索索引已发布', FAILED: '索引失败' }[job.status]}
        {' · '}{job.processed}/{job.chunkCount}{job.failureCode && ` · ${job.failureCode}`}
      </span>}
      {(trigger.error || status.error) && <p role="alert" className="notice error">{(trigger.error ?? status.error)?.message}</p>}
    </div>
  )
}
