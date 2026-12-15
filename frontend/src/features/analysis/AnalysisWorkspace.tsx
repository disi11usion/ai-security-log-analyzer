import { useEffect } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { Sparkles } from 'lucide-react'
import { formatTime } from '../../shared/time/format-time'
import { Loading, Notice, PageHeader, QueryFailure } from '../../shared/ui/page'
import { useAlertCatalog } from '../alerts/useAlertCatalog'
import { SampleImport } from '../ingestion/SampleImport'
import { resolveAlert } from './analysis-display'
import { AutomationPanel } from './AutomationPanel'
import { AlertAnalysis } from './AlertAnalysis'

export function AnalysisWorkspace({ alertId }: { alertId?: string }) {
  const { alerts, rows } = useAlertCatalog()
  const navigate = useNavigate()
  const current = resolveAlert(rows, alertId)
  // Pin the first selection so a background refresh cannot silently change the target.
  useEffect(() => {
    if (alerts.isSuccess && !alerts.isFetching && alertId === undefined && current) {
      void navigate({ to: '/analysis', search: { alert: current.id }, replace: true })
    }
  }, [alertId, current, alerts.isSuccess, alerts.isFetching, navigate])

  return (
    <main className="page">
      <PageHeader title="AI 分析" description="选择告警和分析模型，默认使用本地 Mock。每次重新分析都会保留历史记录。" />
      <AutomationPanel alertId={current?.id} />
      <section className="panel" aria-label="分析对象">
        {alerts.isPending && <Loading label="正在加载告警" />}
        {alerts.isError && <QueryFailure error={alerts.error} retry={alerts.refetch} />}
        {alerts.isSuccess && (rows.length ? (
          <div className="spotlight">
            <span className="tile"><Sparkles size={21} aria-hidden /></span>
            <label className="field">分析对象 · 窗口起点为 UTC
              <select value={current?.id ?? ''} onChange={event => {
                void navigate({ to: '/analysis', search: { alert: event.target.value }, replace: true })
              }}>
                {!current && <option value="" disabled>原告警不可用，请重新选择</option>}
                {rows.map(row => (
                  <option key={row.id} value={row.id}>
                    {row.rule?.name ?? row.ruleCode} · {row.sourceIp ?? '全部 IP'} · {row.sourceKey} · {formatTime(row.windowStart)}
                  </option>
                ))}
              </select>
            </label>
            {current && <span className="tag">命中 {current.hitCount} 次</span>}
          </div>
        ) : <SampleImport />)}
      </section>
      {alerts.isSuccess && current && <AlertAnalysis key={current.id} alertId={current.id} />}
      {alerts.isSuccess && !rows.length && <Notice tone="info">导入样本后，可在这里开始分析并核对证据和知识引用。</Notice>}
    </main>
  )
}
