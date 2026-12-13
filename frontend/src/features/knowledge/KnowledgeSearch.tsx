import { Button, Spinner } from '@heroui/react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Search, ScanSearch } from 'lucide-react'
import { useState } from 'react'
import { Notice } from '../../shared/ui/page'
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
    <section className="panel" aria-labelledby="knowledge-search-title">
      <div className="panel-head">
        <h2 id="knowledge-search-title"><ScanSearch size={17} aria-hidden />检索知识片段</h2>
      </div>
      <form className="panel-body form" onSubmit={event => {
        event.preventDefault()
        if (query.trim() && !search.isPending) search.mutate()
      }}>
        <div className="search-bar">
          <label className="field"><span className="sr-only">查询</span>
            <input value={query} onChange={event => setQuery(event.target.value)} required maxLength={2000}
              placeholder="例如：SSH 暴力破解的排查步骤" />
          </label>
          <Button type="submit" isPending={search.isPending} isDisabled={!query.trim()}><Search size={16} aria-hidden />检索</Button>
        </div>
        <div className="search-options">
          <label className="field">语料类别
            <select value={category} onChange={event => setCategory(event.target.value as Category | '')}>
              <option value="">全部</option>
              {Object.entries(categoryLabels).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
            </select>
          </label>
          <label className="field">检索模式
            <select value={mode} onChange={event => setMode(event.target.value as SearchMode)}>
              <option value="HYBRID">混合检索</option>
              <option value="LEXICAL">全文检索</option>
              <option value="VECTOR">向量检索</option>
            </select>
          </label>
          <label className="field">候选数
            <select value={topK} onChange={event => setTopK(Number(event.target.value))}>
              {[1, 3, 5, 10].map(k => <option key={k}>{k}</option>)}
            </select>
          </label>
        </div>
        {search.isError && <Notice tone="error">{search.error.message}</Notice>}
        {result && (
          <section className="stack" aria-label="知识检索结果">
            <div className="sub-head">
              <h3 role="status">{outcomeLabels[result.outcome]}{result.items.length > 0 && `（${result.items.length} 条）`}</h3>
              {result.space && <span>{result.mode} · {result.space.model} · {result.space.dimensions} 维</span>}
            </div>
            <ol className="hits">
              {result.items.map(hit => (
                <li key={hit.chunkId} className="hit">
                  <h4>{hit.title}{hit.headingPath.length > 0 && <span className="muted"> · {hit.headingPath.join(' / ')}</span>}</h4>
                  <p className="hit-meta">
                    <span>{categoryLabels[hit.category]}</span>
                    <span>版本 {hit.versionNumber}</span>
                    {hit.distance != null && <span>距离 {hit.distance.toFixed(3)}</span>}
                    {hit.ranking?.lexicalRank != null && <span>全文排名 {hit.ranking.lexicalRank}</span>}
                    {hit.ranking?.fusionScore != null && <span>RRF {hit.ranking.fusionScore.toFixed(4)}</span>}
                  </p>
                  <pre className="tape">{hit.content}</pre>
                  <p className="hit-meta"><span><code>{hit.sourceId}</code> 原文 [{hit.sourceStart}, {hit.sourceEnd})</span><span>{hit.source}</span><span>{hit.license}</span></p>
                </li>
              ))}
            </ol>
          </section>
        )}
      </form>
    </section>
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
      {job && <span role="status" className="muted">
        {{ PENDING: '等待索引', INDEXING: '构建中', READY: '检索索引已发布', FAILED: '索引失败' }[job.status]}
        {' · '}{job.processed}/{job.chunkCount}{job.failureCode && ` · ${job.failureCode}`}
      </span>}
      {(trigger.error || status.error) && <Notice tone="error">{(trigger.error ?? status.error)?.message}</Notice>}
    </div>
  )
}
