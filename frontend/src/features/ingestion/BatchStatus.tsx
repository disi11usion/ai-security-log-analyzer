import { Button } from '@heroui/react'
import { useEffect, useState } from 'react'
import { Notice, QueryFailure } from '../../shared/ui/page'
import { request } from '../../shared/api/demo-client'
import { followBatch, type Receipt } from './batch'

const labels = { PENDING: '排队中', RUNNING: '检测中', SUCCEEDED: '检测完成', FAILED: '检测失败' }

export function BatchStatus({ receipt, refresh }: { receipt: Receipt; refresh: () => Promise<void> }) {
  const [current, setCurrent] = useState(receipt)
  const [error, setError] = useState<Error>()
  const [cycle, setCycle] = useState(0)
  const [pending, setPending] = useState(false)
  const [retryError, setRetryError] = useState(false)
  useEffect(() => {
    const controller = new AbortController()
    setError(undefined)
    const read = (id: string, signal: AbortSignal) => request<Receipt>('/batches/' + id, {
      signal: AbortSignal.any([signal, AbortSignal.timeout(10_000)]),
    })
    const start = cycle ? { ...receipt, detectionStatus: 'PENDING' as const, canRetry: false, errorCode: null } : receipt
    followBatch(start, controller.signal, read, setCurrent, refresh)
      .catch(e => { if (!controller.signal.aborted) setError(e) })
    return () => controller.abort()
  }, [receipt, refresh, cycle])

  async function retryDetection() {
    setPending(true)
    try {
      await request('/batches/' + receipt.batchId + '/retry', { method: 'POST' })
      setCycle(n => n + 1)
    } catch { setRetryError(true) }
    finally { setPending(false) }
  }

  const status = current.detectionStatus
  return <div className="stack-sm">
    <Notice tone="ok">已接收 {receipt.received} 条 · 入库 {receipt.accepted} · 拒绝 {receipt.rejected} · 重复 {receipt.duplicate}</Notice>
    <small className="muted">批次 {receipt.batchId}</small>
    <Notice tone={status === 'FAILED' ? 'error' : status === 'SUCCEEDED' ? 'ok' : 'info'}>
      {labels[status]}{status === 'SUCCEEDED' && `，更新告警 ${current.alertsUpdated} 条`}
      {status === 'SUCCEEDED' && ` · 计入 ${current.counted} · 迟到 ${current.tooLate} · 未来时间 ${current.futureEvents}`}
      {current.errorCode && ` · ${current.errorCode}`}
    </Notice>
    {current.canRetry && !retryError && <Button type="button" isPending={pending} onPress={retryDetection}>重试检测</Button>}
    {(error || retryError) && <QueryFailure error={error ?? new Error('重试结果未知，请重新读取批次。')}
      retryLabel="重新读取状态" retry={() => { setRetryError(false); setCycle(n => n + 1) }} />}
  </div>
}
