import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { SlidersHorizontal } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { currentUserQuery } from '../auth/auth-api'
import { sessionEpoch } from '../../app/query-client'
import { HttpError, requestApi, writeWithCsrf } from '../../shared/api/http-client'
import { Loading, Notice, QueryFailure } from '../../shared/ui/page'
import { analysisKey, useCloudStatus, type Provider } from './analysis-api'

interface Policy {
  provider: Provider
  version: number
  enabled: boolean
  ssh: boolean
  requests: boolean
  errors: boolean
  minimumSeverity: 'MEDIUM' | 'HIGH'
  cooldownSeconds: number
  minHitIncrease: number
  perMinute: number
  dailyLimit: number
}

const policyKey = ['analysis-policies'] as const
const limits = [
  ['minHitIncrease', '新增命中门槛', 1, 10000],
  ['cooldownSeconds', '冷却时间（秒）', 0, 86400],
  ['perMinute', '每分钟上限', 1, 60],
  ['dailyLimit', '每日上限（UTC）', 0, 10000],
] as const

export function AutomationPanel({ alertId }: { alertId?: string }) {
  const cloud = useCloudStatus(alertId).data
  const admin = useQuery(currentUserQuery).data?.roles.includes('ADMIN')
  const policy = useQuery({
    queryKey: policyKey, enabled: !!admin,
    queryFn: ({ signal }) => requestApi<Policy>('/analysis-policies', { signal }),
  })
  if (!admin) return null
  if (policy.isPending) return <Loading label="查询自动策略" />
  if (policy.isError) return <QueryFailure error={policy.error} retry={policy.refetch} />
  return <PolicyEditor key={policy.data.version} policy={policy.data} automatic={!!cloud?.automatic} rag={!!cloud?.rag} />
}

function PolicyEditor({ policy, automatic, rag }: { policy: Policy; automatic: boolean; rag: boolean }) {
  const client = useQueryClient()
  const epoch = sessionEpoch()
  const [editing, setEditing] = useState(false)
  const save = useMutation({
    mutationFn: (next: Policy) => writeWithCsrf<Policy>('/analysis-policies/1', 'PATCH', {
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(next),
    }),
    retry: false,
    onSuccess: async updated => {
      if (epoch !== sessionEpoch()) return
      await client.cancelQueries({ queryKey: policyKey })
      if (epoch !== sessionEpoch()) return
      client.setQueryData(policyKey, updated)
      void client.invalidateQueries({ queryKey: analysisKey })
    },
  })
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const provider = data.get('provider') as Provider
    if (!provider) return
    if (provider !== 'MOCK' && data.has('enabled') &&
      !window.confirm('确认自动发送已授权样本的告警摘要到 Cloudflare？知识检索模式还会发送已批准的片段。每日与手动分析合计最多 10 次。')) return
    save.mutate({
      provider,
      version: policy.version, enabled: data.has('enabled'), ssh: data.has('ssh'),
      requests: data.has('requests'), errors: data.has('errors'),
      minimumSeverity: data.get('severity') === 'HIGH' ? 'HIGH' : 'MEDIUM',
      minHitIncrease: Number(data.get('minHitIncrease')), cooldownSeconds: Number(data.get('cooldownSeconds')),
      perMinute: Number(data.get('perMinute')), dailyLimit: Number(data.get('dailyLimit')),
    })
  }
  return <section className="panel" aria-label="自动分析策略">
    <div className="spotlight">
      <span className="tile"><SlidersHorizontal size={20} aria-hidden /></span>
      <div className="highlight">
        <h3>自动分析 · {policy.enabled ? '已启用' : '已关闭'}</h3>
        <p className="muted">{policy.provider === 'CLOUDFLARE_RAG' ? 'GLM + BGE-M3' : policy.provider === 'CLOUDFLARE' ? 'Cloudflare GLM' : '本地 Mock'} · 策略 v{policy.version} · 冷却 {policy.cooldownSeconds} 秒 · 每日上限 {policy.dailyLimit} 次</p>
      </div>
      <Button variant="outline" isDisabled={save.isPending} aria-expanded={editing}
        onPress={() => { setEditing(!editing); save.reset() }}>{editing ? '取消编辑' : '配置策略'}</Button>
    </div>
    {editing && <form className="panel-body form" onSubmit={submit}>
      <label className="row"><input type="checkbox" name="enabled" defaultChecked={policy.enabled} />启用自动分析</label>
      <label className="field">自动分析模型
        <select name="provider" defaultValue={policy.provider ?? 'MOCK'}>
          <option value="MOCK">本地 Mock</option>
          <option value="CLOUDFLARE" disabled={!automatic && policy.provider !== 'CLOUDFLARE'}>Cloudflare · GLM-4.7-Flash</option>
          <option value="CLOUDFLARE_RAG" disabled={(!automatic || !rag) && policy.provider !== 'CLOUDFLARE_RAG'}>GLM + BGE-M3 知识检索</option>
        </select>
      </label>
      <p className="muted">云端另有每日 10 次共享上限。仅处理获准来源，其余跳过。{!automatic && '后端未开放自动云端调用。'}</p>
      <fieldset className="stack-sm">
        <legend>触发规则</legend>
        <div className="row">
          <label><input type="checkbox" name="ssh" defaultChecked={policy.ssh} /> SSH 登录失败</label>
          <label><input type="checkbox" name="requests" defaultChecked={policy.requests} /> HTTP 请求频率</label>
          <label><input type="checkbox" name="errors" defaultChecked={policy.errors} /> HTTP 4xx</label>
        </div>
      </fieldset>
      <div className="fields">
        <label className="field">规则严重度
          <select name="severity" defaultValue={policy.minimumSeverity}>
            <option value="MEDIUM">中危及以上</option><option value="HIGH">仅高危</option>
          </select>
        </label>
        {limits.map(([name, label, min, max]) => <label key={name} className="field">{label}
          <input type="number" name={name} min={min} max={max} defaultValue={policy[name]} required />
        </label>)}
      </div>
      <p className="muted">仅处理保存后新增或更新的告警。修改策略会使旧版本待执行任务失效。每日上限设为 0 时，自动任务将跳过分析。人工分析仍可使用。</p>
      {save.isError && <Notice tone="error">{save.error instanceof HttpError && save.error.status === 409
        ? '策略已被其他管理员更新，请重新读取。' : save.error instanceof HttpError && save.error.status === 400
          ? '请至少选择一条符合严重度的规则，并检查限额。' : save.error.message}</Notice>}
      <div className="row">
        <Button type="submit" isPending={save.isPending}>保存策略</Button>
        {save.isError && <Button type="button" variant="outline" onPress={() => void client.invalidateQueries({ queryKey: policyKey })}>重新读取</Button>}
      </div>
    </form>}
  </section>
}
