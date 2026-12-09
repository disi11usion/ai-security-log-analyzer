import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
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
  return (
    <section className="text-import" aria-label="Mock RAG 分析">
      <div className="text-import-form">
        <h3>Mock RAG 分析</h3>
        <Button variant="outline" onPress={() => start.mutate()} isPending={start.isPending}>
          {history.data?.items.length ? '重新分析' : '开始 Mock 分析'}
        </Button>
        {start.isError && <p role="alert" className="notice error">{start.error.message}</p>}
        {history.isPending && <p role="status">正在加载分析历史…</p>}
        {history.isError && <p role="alert">{history.error.message}</p>}
        {history.data?.items.length === 0 && <p className="muted">暂无分析记录。</p>}
        {!!history.data?.items.length && (
          <>
            <label>分析历史
              <select value={history.data.items.some(row => row.id === id) ? id : ''} onChange={event => setSelected(event.target.value)}>
                {!history.data.items.some(row => row.id === id) && <option value="">正在更新历史</option>}
                {history.data.items.map(row => <option key={row.id} value={row.id}>{formatTime(row.createdAt)} · {statusLabels[row.status]}</option>)}
              </select>
            </label>
            {page > 0 || history.data.hasNext ? <div className="flex gap-2">
              <Button size="sm" variant="outline" isDisabled={page === 0} onPress={() => changePage(page - 1)}>上一页分析</Button>
              <Button size="sm" variant="outline" isDisabled={!history.data.hasNext} onPress={() => changePage(page + 1)}>下一页分析</Button>
            </div> : null}
          </>
        )}
        {id && detail.isPending && <p role="status">正在加载分析详情…</p>}
        {detail.isError && <div><p role="alert">{detail.error.message}</p><Button size="sm" onPress={() => void detail.refetch()}>重试读取</Button></div>}
        {detail.data && <AnalysisResult detail={detail.data} />}
      </div>
    </section>
  )
}

function AnalysisResult({ detail }: { detail: AnalysisDetail }) {
  const { summary, evidence, result } = detail
  const output = result?.output
  return (
    <div className="space-y-3">
      <p role="status">分析状态 · {statusLabels[summary.status]}{summary.reasonCode && ` · ${reasons[summary.reasonCode] ?? '请查看分析状态。'}`}</p>
      <p>规则命中 {evidence.hitCount} 条 · 日志样本 {evidence.events.length} 条</p>
      {evidence.statistics && <div className="muted">
        <p>当前窗口可读 {evidence.statistics.observedCount} 条 · 样本省略 {evidence.statistics.omittedCount} 条 · 时间/状态分层 v{evidence.statistics.samplingVersion}</p>
        <p>完整可读窗口每分钟计数 {Object.entries(evidence.statistics.minuteCounts).map(([minute, count]) => `+${minute}分 ${count}`).join('，') || '—'}</p>
        {Object.keys(evidence.statistics.statusCounts).length > 0 &&
          <p>状态码 {Object.entries(evidence.statistics.statusCounts).map(([code, count]) => `${code} × ${count}`).join('，')}</p>}
      </div>}
      {output && result && (
        <>
          <p>规则严重度 <strong>{evidence.ruleSeverity}</strong> · Mock 评估 <strong>{output.assessedSeverity}</strong></p>
          {output.claims ? <>
            <p><strong>已观察事实</strong> · {output.claims.observed.windowMinutes} 分钟窗口内读取 {output.claims.observed.observedEvents} 条合格事件。</p>
            <p><strong>待验证假设</strong> · {output.claims.hypothesis.description}</p>
          </> : <p><strong>{output.suspectedThreatType}</strong> · {output.summary}</p>}
          {result.retrievalOutcome === 'LOW_RELEVANCE' && <p className="muted">知识候选相关性不足，已改用窗口证据。</p>}
          <h4>证据引用</h4>
          <ul>{output.evidence.map(ref => {
            const entry = evidence.events.find(event => event.alias === ref.alias)
            return <li key={ref.alias}>{ref.alias} · {entry && formatTime(entry.time)} · {ref.reason} {entry && <code className="break-all">{entry.logId}</code>}</li>
          })}</ul>
          <h4>知识引用</h4>
          {output.knowledgeReferences.length === 0 && <p className="muted">没有引用的知识片段。</p>}
          <ul>{output.knowledgeReferences.map(ref => {
            const source = result.citations.find(citation => citation.alias === ref.alias)
            return <li key={ref.alias}>{ref.alias} · {source
              ? <><code>{source.sourceId}</code> [{source.sourceStart}, {source.sourceEnd}) · {ref.reason}</>
              : '引用已失效。'}</li>
          })}</ul>
          {([
            ['其他可能解释', output.alternativeExplanations],
            ['误报核查', output.falsePositiveConsiderations],
            ['调查建议', output.recommendedInvestigationSteps],
            ['缓解建议', output.recommendedMitigations],
            ['限制', output.limitations],
          ] as const).map(([label, entries]) => (
            <div key={label}><h4>{label}</h4><ul>{entries.map((entry, index) => <li key={index}>{entry}</li>)}</ul></div>
          ))}
          <p className="muted">{summary.modelVersion} · {summary.promptVersion}</p>
        </>
      )}
    </div>
  )
}
