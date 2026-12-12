import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Sparkles } from 'lucide-react'
import { useRef, useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { Loading, Notice, QueryFailure } from '../../shared/ui/page'
import { analysisKey, getAnalysis, listAnalyses, startAnalysis, type AnalysisDetail, type AnalysisStatus } from './analysis-api'

const statusLabels: Record<AnalysisStatus, string> = {
  PENDING: '等待分析', RUNNING: '分析中', SUCCEEDED: '已完成', FAILED: '分析失败', SKIPPED: '已跳过',
}
const reasons: Record<string, string> = {
  REQUESTER_REVOKED: '发起者权限已变更。', MODEL_DISABLED: 'Mock 分析已停用。', NO_EVIDENCE: '该告警没有可用的日志证据。',
  BUDGET_DENIED: '检索未取得调用预算。', RETRIEVAL_UNAVAILABLE: '知识检索暂不可用。',
  INVALID_MODEL_OUTPUT: '分析结果未通过结构或引用校验。', LEASE_EXHAUSTED: '任务恢复次数已达上限。',
  CONFIG_VERSION_UNAVAILABLE: '该任务所用的模型或上下文版本已不可用。', ANALYSIS_FAILED: '分析暂不可用。',
}
const active = (status: AnalysisStatus) => status === 'PENDING' || status === 'RUNNING'

export function AlertAnalysis({ alertId }: { alertId: string }) {
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState('')
  const request = useRef<string | null>(null)
  const client = useQueryClient()
  const history = useQuery({
    queryKey: [...analysisKey, alertId, 'history', page],
    queryFn: ({ signal }) => listAnalyses(alertId, page, signal),
    refetchInterval: query => query.state.status !== 'error' && query.state.data?.items.some(row => active(row.status)) ? 1000 : false,
  })
  const start = useMutation({
    mutationFn: () => {
      request.current ??= crypto.randomUUID()
      return startAnalysis(alertId, request.current)
    },
    onSuccess: row => {
      request.current = null
      setPage(0)
      setSelected(row.id)
      return client.invalidateQueries({ queryKey: [...analysisKey, alertId] })
    },
  })
  const id = selected || history.data?.items[0]?.id || ''
  const detail = useQuery({
    queryKey: [...analysisKey, alertId, 'detail', id],
    queryFn: ({ signal }) => getAnalysis(id, signal),
    enabled: id !== '',
    refetchInterval: query => query.state.status !== 'error' && query.state.data && active(query.state.data.summary.status) ? 1000 : false,
  })
  const changePage = (next: number) => {
    setSelected('')
    setPage(next)
  }
  const hasHistory = !!history.data?.items.length
  return (
    <section className="analysis" aria-labelledby="analysis-title">
      <div className="sub-head">
        <h3 id="analysis-title">Mock RAG 分析</h3>
        <Button size="sm" variant={hasHistory ? 'outline' : 'primary'} onPress={() => start.mutate()} isPending={start.isPending}>
          <Sparkles size={15} aria-hidden />{hasHistory ? '重新分析' : '开始分析'}
        </Button>
      </div>
      <p className="muted">使用 Mock 模型，不调用真实云端服务。结论只是建议，不会自动执行任何处置。</p>
      {start.isError && <Notice tone="error">{start.error.message}</Notice>}
      {history.isPending && <Loading label="正在加载分析历史" />}
      {history.isError && <QueryFailure error={history.error} retry={history.refetch} />}
      {history.data?.items.length === 0 && <p className="muted">这条告警还没有分析记录。</p>}
      {hasHistory && history.data && (
        <div className="row">
          <label className="field" style={{ flex: '1 1 14rem' }}>分析记录
            <select value={history.data.items.some(row => row.id === id) ? id : ''} onChange={event => setSelected(event.target.value)}>
              {!history.data.items.some(row => row.id === id) && <option value="">正在更新历史</option>}
              {history.data.items.map(row => <option key={row.id} value={row.id}>{formatTime(row.createdAt)} · {statusLabels[row.status]}</option>)}
            </select>
          </label>
          {page > 0 || history.data.hasNext ? <div className="row" style={{ alignSelf: 'end' }}>
            <Button size="sm" variant="outline" isDisabled={page === 0} onPress={() => changePage(page - 1)}>上一页分析</Button>
            <Button size="sm" variant="outline" isDisabled={!history.data.hasNext} onPress={() => changePage(page + 1)}>下一页分析</Button>
          </div> : null}
        </div>
      )}
      {id && detail.isPending && <Loading label="正在加载分析详情" />}
      {detail.isError && <QueryFailure error={detail.error} retry={detail.refetch} retryLabel="重试读取" />}
      {detail.data && <AnalysisResult detail={detail.data} />}
    </section>
  )
}

function List({ title, entries }: { title: string; entries: readonly string[] }) {
  if (entries.length === 0) return null
  return <div className="stack-sm"><h4>{title}</h4><ul className="plain">{entries.map((entry, index) => <li key={index}>{entry}</li>)}</ul></div>
}

function AnalysisResult({ detail }: { detail: AnalysisDetail }) {
  const { summary, evidence, result } = detail
  const output = result?.output
  const statistics = evidence.statistics
  return (
    <div className="stack">
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <span className="analysis-status" data-status={summary.status} role="status">
          {statusLabels[summary.status]}{summary.reasonCode && `：${reasons[summary.reasonCode] ?? '请查看分析状态。'}`}
        </span>
        <span className="provenance">规则命中 {evidence.hitCount} 条 · 样本 {evidence.events.length} 条</span>
      </div>
      {!result && detail.unavailableKnowledgeAliases.length > 0 && (
        <Notice tone="info">分析使用的知识已不可用，已隐藏生成内容。可按当前证据重新分析。</Notice>
      )}
      {statistics && (
        <div className="muted">
          <p>当前窗口可读 {statistics.observedCount} 条，样本省略 {statistics.omittedCount} 条（时间/状态分层 v{statistics.samplingVersion}）。</p>
          <p>每分钟计数：{Object.entries(statistics.minuteCounts).map(([minute, count]) => `+${minute} 分 ${count}`).join('，') || '—'}</p>
          {Object.keys(statistics.statusCounts).length > 0 &&
            <p>状态码：{Object.entries(statistics.statusCounts).map(([code, count]) => `${code} × ${count}`).join('，')}</p>}
        </div>
      )}
      {output && result && (
        <>
          <dl className="facts">
            <div><dt>规则严重度</dt><dd>{evidence.ruleSeverity}</dd></div>
            <div><dt>Mock 评估严重度</dt><dd>{output.assessedSeverity}</dd></div>
          </dl>
          {output.claims ? <>
            <div className="claim" data-kind="observed">
              <h4>已观察事实</h4>
              <p>{output.claims.observed.windowMinutes} 分钟窗口内读取到 {output.claims.observed.observedEvents} 条合格事件。</p>
            </div>
            <div className="claim" data-kind="hypothesis">
              <h4>待验证假设</h4>
              <p className="tape">{output.claims.hypothesis.description}</p>
            </div>
          </> : (
            <div className="claim">
              <h4>{output.suspectedThreatType}</h4>
              <p className="tape">{output.summary}</p>
            </div>
          )}
          {result.retrievalOutcome === 'LOW_RELEVANCE' && <Notice tone="info">知识候选相关性不足，已改用窗口证据。</Notice>}
          <div className="stack-sm">
            <h4>证据引用</h4>
            <ul className="refs">{output.evidence.map(ref => {
              const entry = evidence.events.find(event => event.alias === ref.alias)
              return (
                <li key={ref.alias}>
                  <span>{ref.alias}：{ref.reason}</span>
                  {entry && <span className="ref-meta">{formatTime(entry.time)} UTC · <code className="break-all">{entry.logId}</code></span>}
                </li>
              )
            })}</ul>
          </div>
          <div className="stack-sm">
            <h4>知识引用</h4>
            {output.knowledgeReferences.length === 0 && <p className="muted">没有引用知识片段。</p>}
            <ul className="refs">{output.knowledgeReferences.map(ref => {
              const source = result.citations.find(citation => citation.alias === ref.alias)
              return (
                <li key={ref.alias}>
                  <span>{ref.alias}：{source ? ref.reason : '引用已失效。'}</span>
                  {source && <span className="ref-meta"><code>{source.sourceId}</code> 原文 [{source.sourceStart}, {source.sourceEnd})</span>}
                </li>
              )
            })}</ul>
          </div>
          <List title="其他可能解释" entries={output.alternativeExplanations} />
          <List title="误报核查" entries={output.falsePositiveConsiderations} />
          <List title="调查建议" entries={output.recommendedInvestigationSteps} />
          <List title="缓解建议" entries={output.recommendedMitigations} />
          <List title="限制" entries={output.limitations} />
          <p className="provenance">{summary.modelVersion} · {summary.promptVersion}</p>
        </>
      )}
    </div>
  )
}
