import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { sessionEpoch } from '../../app/query-client'
import { Notice } from '../../shared/ui/page'
import { request } from '../../shared/api/demo-client'
import { HttpError } from '../../shared/api/http-client'
import type { Receipt } from './batch'
import { batchOptions, saveReceipt, trackingLimit, rereadBatch } from './batch-queries'

const labels = { PENDING: '排队中', RUNNING: '检测中', SUCCEEDED: '检测完成', FAILED: '检测失败' }

export function BatchStatus({ id }: { id: string }) {
  const client = useQueryClient()
  const epoch = sessionEpoch()
  const options = batchOptions(client, id)
  const query = useQuery(options)
  const current = query.data?.receipt
  const started = query.data?.started
  const active = current?.detectionStatus === 'PENDING' || current?.detectionStatus === 'RUNNING'
  const [expired, setExpired] = useState<number>()
  useEffect(() => {
    if (!active || !started) return
    const timer = setTimeout(() => setExpired(started), Math.max(0, started + trackingLimit - Date.now()))
    return () => clearTimeout(timer)
  }, [started, active])
  const retry = useMutation({
    mutationFn: () => request<Receipt>('/batches/' + id + '/retry', { method: 'POST' }),
    retry: false, networkMode: 'always',
    onSuccess: value => saveReceipt(client, value, epoch),
  })
  function reread() {
    retry.reset()
    rereadBatch(client, id)
  }
  const denied = query.error instanceof HttpError && [401, 403, 404].includes(query.error.status)
  const visible = !denied && current
  const pause = query.isPaused ? '网络暂时断开，等待恢复。'
    : retry.isError ? '重试结果未知，请重新读取状态。'
    : query.error ? '读取状态失败，自动跟踪暂停。' + query.error.message
    : active && expired === started ? '自动跟踪已暂停，后台可能仍在检测。' : null
  return <div className="stack-sm">
    {visible && <>
      <Notice tone="ok">已接收 {current.received} 条 · 入库 {current.accepted} · 拒绝 {current.rejected} · 重复 {current.duplicate}</Notice>
      <small className="muted">批次 {id}</small>
      <Notice tone={current.detectionStatus === 'FAILED' ? 'error' : active ? 'info' : 'ok'}>
        {labels[current.detectionStatus]}
        {current.detectionStatus === 'SUCCEEDED' && `，更新告警 ${current.alertsUpdated} 条 · 计入 ${current.counted} · 迟到 ${current.tooLate} · 未来时间 ${current.futureEvents}`}
        {current.errorCode && ` · ${current.errorCode}`}
      </Notice>
      {current.canRetry && !pause && <Button type="button" isPending={retry.isPending} onPress={() => retry.mutate()}>重试检测</Button>}
    </>}
    {query.isLoading && <Notice tone="info">正在读取批次…</Notice>}
    {pause && <Notice tone="info">{pause}</Notice>}
    {(pause || current?.detectionStatus === 'FAILED') &&
      <Button type="button" variant="outline" isDisabled={query.isFetching || retry.isPending} onPress={reread}>重新读取状态</Button>}
  </div>
}
