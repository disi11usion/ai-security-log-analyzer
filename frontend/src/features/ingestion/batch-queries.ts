import { isCancelledError, queryOptions, type QueryClient } from '@tanstack/react-query'
import { sessionEpoch } from '../../app/query-client'
import { request } from '../../shared/api/demo-client'
import { HttpError, NetworkError } from '../../shared/api/http-client'
import type { Receipt } from './batch'

export const batchKey = (id: string) => ['ingestion', 'batch', sessionEpoch(), id] as const
export const trackingLimit = 120_000
export type Tracked = { receipt: Receipt; started: number }

export function interval(data?: Tracked, now = Date.now()) {
  if (!data) return false
  const { detectionStatus } = data.receipt
  if (detectionStatus !== 'PENDING' && detectionStatus !== 'RUNNING') return false
  const age = now - data.started
  if (age >= trackingLimit) return false
  return age >= 30_000 ? 5000 : detectionStatus === 'RUNNING' ? 1000 : 2000
}

export function retryRead(count: number, error: Error) {
  if (count >= 2 || isCancelledError(error) || error.name === 'AbortError') return false
  return error instanceof NetworkError || error.name === 'TimeoutError'
    || (error instanceof HttpError && [502, 503, 504].includes(error.status))
}

function refresh(client: QueryClient) {
  for (const queryKey of [['alerts'], ['log-explorer']]) void client.invalidateQueries({ queryKey })
  void client.invalidateQueries({
    predicate: q => q.queryKey[0] === 'alert-analysis' && q.queryKey[2] === 'history',
  })
}

export function saveReceipt(client: QueryClient, receipt: Receipt, epoch = sessionEpoch()) {
  if (epoch !== sessionEpoch()) return
  const key = batchKey(receipt.batchId)
  const previous = client.getQueryData<Tracked>(key)
  void client.cancelQueries({ queryKey: key, exact: true })
  client.setQueryData<Tracked>(key, { receipt, started: Date.now() })
  if (receipt.detectionStatus === 'SUCCEEDED' && previous?.receipt.detectionStatus !== 'SUCCEEDED') refresh(client)
}

export function rereadBatch(client: QueryClient, id: string) {
  const key = batchKey(id)
  const state = client.getQueryState<Tracked>(key)
  if (!state) return // First lookup fetches on mount.
  const filter = { queryKey: key, exact: true }
  if (state.error instanceof HttpError && [401, 403, 404].includes(state.error.status)) {
    void client.resetQueries(filter)
    return
  }
  if (state.data) client.setQueryData<Tracked>(key, { ...state.data, started: Date.now() })
  void client.refetchQueries(filter)
}

export function batchOptions(client: QueryClient, id: string) {
  const key = batchKey(id)
  return queryOptions({
    queryKey: key,
    queryFn: async ({ signal }): Promise<Tracked> => {
      const previous = client.getQueryData<Tracked>(key)
      const started = previous?.started ?? Date.now()
      const remaining = trackingLimit - (Date.now() - started)
      if (remaining <= 0) throw new Error('自动跟踪已暂停，后台可能仍在检测。')
      const timed = AbortSignal.any([signal, AbortSignal.timeout(Math.min(10_000, remaining))])
      const receipt = await request<Receipt>('/batches/' + encodeURIComponent(id), { signal: timed })
      timed.throwIfAborted()
      if (receipt.batchId !== id || key[2] !== sessionEpoch()) throw new Error('批次或会话已变更。')
      // One transition per shared fetch, independent of the number of observers.
      if (receipt.detectionStatus === 'SUCCEEDED' && previous?.receipt.detectionStatus !== 'SUCCEEDED') refresh(client)
      return { receipt, started }
    },
    staleTime: 1000,
    gcTime: 180_000,
    retry: retryRead,
    retryDelay: n => Math.min(500 * 2 ** n, 2000),
    refetchInterval: q => q.state.error ? false : interval(q.state.data),
    refetchIntervalInBackground: false,
    refetchOnMount: q => !q.state.error && !!interval(q.state.data),
    retryOnMount: false,
    refetchOnWindowFocus: q => !q.state.error && !!interval(q.state.data),
    refetchOnReconnect: q => !q.state.error && !!interval(q.state.data),
  })
}
