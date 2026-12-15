import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Clock3, Cpu, FileText, Sparkles } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { Loading, Notice, QueryFailure } from '../../shared/ui/page'
import { elapsedMilliseconds } from './analysis-display'
import { useCloudStatus, type Provider, analysisKey, getAnalysis, listAnalyses, startAnalysis, type AnalysisDetail, type AnalysisStatus } from './analysis-api'

const statusLabels: Record<AnalysisStatus, string> = {
  PENDING: '等待分析', RUNNING: '分析中', SUCCEEDED: '已完成', FAILED: '分析失败', SKIPPED: '已跳过',
}
const reasons: Record<string, string> = {
  CLOUD_NOT_ALLOWED: '未满足云端授权条件，已停止发送。', CLOUD_NO_RETRY: '任务已中断，为避免重复计费没有重发。',
  CLOUD_FAILED: '云端调用或用量核对失败，已保留额度。', NO_APPROVED_KNOWLEDGE: '没有可发送的已授权知识片段，已停止分析。',
  POLICY_CHANGED: '策略已更新或关闭，旧任务已跳过。', RATE_LIMITED: '已达到每分钟分析上限。',
  MOCK_REQUIRED: '自动分析仅支持本地 Mock。', FILTERED: '当前规则或严重度不在自动分析范围内。',
  BELOW_DELTA: '新增命中未达到再次分析的门槛。', DISPATCH_ERROR: '调度暂时失败。',
  DUPLICATE: '相同证据已有分析记录。', SUPERSEDED: '证据已更新，由最新修订处理。',
  REQUESTER_REVOKED: '发起者权限已变更。', MODEL_DISABLED: 'Mock 分析已停用。', NO_EVIDENCE: '该告警没有可用的日志证据。',
  BUDGET_DENIED: '本次分析未取得调用预算。', RETRIEVAL_UNAVAILABLE: '知识检索暂不可用。',
  INVALID_MODEL_OUTPUT: '分析结果未通过结构或引用校验。', LEASE_EXHAUSTED: '任务恢复次数已达上限。',
  CONFIG_VERSION_UNAVAILABLE: '该任务所用的模型或上下文版本已不可用。', ANALYSIS_FAILED: '分析暂不可用。',
}
const active = (status: AnalysisStatus) => status === 'PENDING' || status === 'RUNNING'

export function AlertAnalysis({ alertId }: { alertId: string }) {
  const cloud = useCloudStatus(alertId)
  const quota = cloud.data
  const [provider, setProvider] = useState<Provider>('MOCK')
  const live = provider !== 'MOCK'
  const unavailable = !quota?.eligible || quota.blocked || quota.used >= quota.limit
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState('')
  const request = useRef<{ key: string; parentId?: string } | null>(null)
  const client = useQueryClient()
  const history = useQuery({
    queryKey: [...analysisKey, alertId, 'history', page],
    queryFn: ({ signal }) => listAnalyses(alertId, page, signal),
    refetchInterval: query => {
      const page = query.state.data
      if (!page || query.state.error) return false
      if (page.items.some(row => active(row.status))) return 1000
      if (page.automation?.state !== 'PENDING') return false
      return page.automation.reason === 'COOLDOWN' ? 15000 : 1500
    },
  })
  const start = useMutation({
    retry: false,
    mutationFn: () => {
      request.current ??= { key: crypto.randomUUID(), parentId: id || undefined }
      return startAnalysis(alertId, request.current.key, request.current.parentId, provider)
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
    // Recheck knowledge visibility before showing a previously viewed analysis.
    gcTime: 0,
    refetchInterval: query => query.state.status !== 'error' && query.state.data && active(query.state.data.summary.status) ? 1000 : false,
  })
  const completedAt = detail.data?.summary.completedAt
  useEffect(() => {
    if (completedAt) void client.invalidateQueries({ queryKey: [...analysisKey, alertId, 'cloud-status'] })
  }, [completedAt, alertId, client])
  function submit() {
    if (live && (!quota || !window.confirm([
      '确认使用 Cloudflare Workers AI 分析这条告警？',
      '仅发送规则、计数、事件别名与状态类别。不会发送原始日志。',
      provider === 'CLOUDFLARE_RAG' ? '另发送已批准的知识片段，最多一次 BGE-M3 和一次 GLM。' : '调用一次 GLM。',
      `每次请求预留输入 ${quota.maxInput} Token，GLM 最多输出 ${quota.maxOutput} Token。失败也占用今日名额，不自动重试。`,
    ].join('\n')))) return
    start.mutate()
  }
  const changePage = (next: number) => {
    setSelected('')
    setPage(next)
  }
  const decision = history.data?.automation
  const hasHistory = !!history.data?.items.length
  const running = history.data?.items.some(row => active(row.status)) ||
    (detail.data && active(detail.data.summary.status))
  const cloudDisabled = live && (unavailable || (provider === 'CLOUDFLARE_RAG' && !quota?.rag))
  return (
    <section className="panel analysis" aria-labelledby="analysis-title">
      <div className="sub-head">
        <h3 id="analysis-title">分析记录</h3>
        <Button isDisabled={running || history.isPending || (cloudDisabled && !start.isError)} onPress={submit} isPending={start.isPending}>
          <Sparkles size={15} aria-hidden />{running ? '分析中' : start.isError ? '重试原请求' : hasHistory ? '重新分析' : '开始分析'}
        </Button>
      </div>
      {quota && <div className="spotlight">
        <label className="field">分析模型
          <select value={provider} disabled={start.isPending} onChange={event => {
            request.current = null
            start.reset()
            setProvider(event.target.value as Provider)
          }}>
            <option value="MOCK">本地 Mock</option>
            <option value="CLOUDFLARE" disabled={unavailable}>Cloudflare · GLM-4.7-Flash</option>
            <option value="CLOUDFLARE_RAG" disabled={unavailable || !quota.rag}>GLM + BGE-M3 知识检索</option>
          </select>
        </label>
        <div className="highlight">
          <strong>今日云端分析 · {quota.used} / {quota.limit}</strong>
          <p className="muted">{!quota.enabled ? '云端未启用，请检查后端授权配置。'
            : !quota.eligible ? '此告警来源未获云端授权。' : quota.blocked ? '供应商额度或回执异常，今日已暂停。'
            : quota.used >= quota.limit ? '今日额度已用完。' : '手动和自动共用额度，UTC 零点重置。'}</p>
        </div>
      </div>}
      {cloud.isError && <Notice tone="info">云端状态暂不可用，仍可使用本地 Mock。</Notice>}
      <p className="muted">分析建议需人工复核，不会自动执行处置。</p>
      {decision?.reason === 'SHARED_EVIDENCE' && (
        <Notice tone="info">与已有告警共享事件，已复用关联分析。下方展示原分析的证据范围。</Notice>
      )}
      {decision && decision.state !== 'QUEUED' && decision.reason !== 'POLICY_DISABLED' &&
        <Notice tone={decision.state === 'FAILED' ? 'error' : 'info'}>
          自动分析 · {decision.reason === 'COOLDOWN' ? '冷却至 ' + formatTime(decision.availableAt) + ' UTC'
            : decision.state === 'PENDING' ? '等待调度' : reasons[decision.reason ?? ''] ?? '本次未触发'}
        </Notice>}
      {start.isError && <Notice tone="error">{start.error.message}</Notice>}
      {history.isPending && <Loading label="正在加载分析历史" />}
      {history.isError && <QueryFailure error={history.error} retry={history.refetch} />}
      {history.data?.items.length === 0 && <p className="muted">这条告警还没有分析记录。</p>}
      {hasHistory && history.data && (
        <div className="row">
          <label className="field" style={{ flex: '1 1 14rem' }}>发起时间（UTC）
            <select value={history.data.items.some(row => row.id === id) ? id : ''} onChange={event => setSelected(event.target.value)}>
              {!history.data.items.some(row => row.id === id) && <option value="">正在更新历史</option>}
              {history.data.items.map(row => <option key={row.id} value={row.id}>{formatTime(row.createdAt)} · {row.triggerKind === 'AUTO' ? '自动' : '人工'} · {statusLabels[row.status]}</option>)}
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
      {detail.isSuccess && <AnalysisResult detail={detail.data} />}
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
  const duration = elapsedMilliseconds(summary)
  return (
    <div className="stack">
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <span className="analysis-status" data-status={summary.status} role="status">
          {statusLabels[summary.status]}{summary.reasonCode && `：${reasons[summary.reasonCode] ?? '请查看分析状态。'}`}
        </span>
        <span className="provenance">{evidence.signal ? '来源事件' : '规则命中'} {evidence.hitCount} 条 · 样本 {evidence.events.length} 条</span>
      </div>
      <p className="muted">{summary.triggerKind === 'AUTO'
        ? `自动分析 · 策略 v${summary.policyVersion} · 关联 ${summary.memberCount} 条告警 · 主规则 ${evidence.ruleCode}`
        : summary.parentId ? '人工重分析 · 原记录 ' + summary.parentId : '人工分析'}</p>
      {detail.usage?.map(call => <p className="muted" key={call.purpose}>
        {call.purpose === 'CHAT' ? 'GLM' : 'BGE-M3'} · {call.state === 'SETTLED'
          ? `输入 ${call.inputTokens} · 输出 ${call.outputTokens} Token`
          : `已保留额度 · ${call.state}`}
      </p>)}
      <div className="run-meta">
        <span><Cpu size={15} aria-hidden />模型 {summary.modelVersion}</span>
        <span><FileText size={15} aria-hidden />提示词 {summary.promptVersion}</span>
        {duration !== null && (
          <span><Clock3 size={15} aria-hidden />总耗时 {duration} ms（含排队）</span>
        )}
      </div>
      {!result && detail.unavailableKnowledgeAliases.length > 0 && (
        <Notice tone="info">分析使用的知识已不可用，已隐藏生成内容。可按当前证据重新分析。</Notice>
      )}
      {evidence.signal && <p className="muted">Z = {evidence.signal.score.toFixed(3)} · 阈值 {evidence.signal.threshold} · {evidence.signal.samples} 个历史窗 · 修订 {evidence.signal.revision}</p>}
      {statistics && (
        <details className="muted">
          <summary>窗口统计与抽样</summary>
          <p>当前窗口可读 {statistics.observedCount} 条，样本省略 {statistics.omittedCount} 条（时间/状态分层 v{statistics.samplingVersion}）。</p>
          <p>每分钟计数：{Object.entries(statistics.minuteCounts).map(([minute, count]) => `+${minute} 分 ${count}`).join('，') || '—'}</p>
          {Object.keys(statistics.statusCounts).length > 0 &&
            <p>状态码：{Object.entries(statistics.statusCounts).map(([code, count]) => `${code} × ${count}`).join('，')}</p>}
        </details>
      )}
      {output && result && (
        <>
          <div className="stack-sm">
            <h4>分析摘要</h4>
            <p className="tape">{output.summary}</p>
          </div>
          <dl className="facts">
            <div><dt>规则严重度</dt><dd>{evidence.ruleSeverity}</dd></div>
            <div><dt>模型评估严重度</dt><dd>{output.assessedSeverity}</dd></div>
          </dl>
          {output.claims && <>
            <div className="claim" data-kind="observed">
              <h4>已观察事实</h4>
              <p>{output.claims.observed.windowMinutes} 分钟窗口内读取到 {output.claims.observed.observedEvents} 条合格事件。</p>
            </div>
            <div className="claim" data-kind="hypothesis">
              <h4>待验证假设</h4>
              <p className="tape">{output.claims.hypothesis.description}</p>
            </div>
          </>}
          {!output.claims && <p className="tape">{output.suspectedThreatType}</p>}
          {result.retrievalOutcome === 'LOW_RELEVANCE' && <Notice tone="info">知识候选相关性不足，已改用窗口证据。</Notice>}
          <div className="stack-sm">
            <h4>证据引用 <span className="count">{output.evidence.length}</span></h4>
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
            <h4>知识引用 <span className="count">{output.knowledgeReferences.length}</span></h4>
            {output.knowledgeReferences.length === 0 && <p className="muted">没有引用知识片段。</p>}
            <ul className="refs">{output.knowledgeReferences.map(ref => {
              const source = result.citations.find(citation => citation.alias === ref.alias)
              return (
                <li key={ref.alias}>
                  <span>{ref.alias}：{source ? ref.reason : '引用已失效。'}</span>
                  {source && (
                    <details className="ref-meta">
                      <summary>原文 [{source.sourceStart}, {source.sourceEnd}) · 查看来源</summary>
                      <p>来源 <code>{source.sourceId}</code></p>
                      <p>版本 <code>{source.versionId}</code></p>
                      <p>分块 <code>{source.chunkId}</code></p>
                    </details>
                  )}
                </li>
              )
            })}</ul>
          </div>
          <List title="其他可能解释" entries={output.alternativeExplanations} />
          <List title="误报核查" entries={output.falsePositiveConsiderations} />
          <List title="调查建议" entries={output.recommendedInvestigationSteps} />
          <List title="缓解建议" entries={output.recommendedMitigations} />
          <List title="限制" entries={output.limitations} />
        </>
      )}
    </div>
  )
}
