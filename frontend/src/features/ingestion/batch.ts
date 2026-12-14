export interface Receipt {
  batchId: string
  received: number
  accepted: number
  rejected: number
  duplicate: number
  detectionStatus: 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'
  errorCode: string | null
  alertsUpdated: number | null
  counted: number | null
  tooLate: number | null
  futureEvents: number | null
  canRetry: boolean
}

// A retry retains both the original input and the key, even after form edits.
export function submission<T>(send: (key: string) => Promise<T>) {
  const key = crypto.randomUUID()
  return () => send(key)
}

export async function followBatch(initial: Receipt, signal: AbortSignal,
  read: (id: string, signal: AbortSignal) => Promise<Receipt>,
  update: (value: Receipt) => void, refresh: () => Promise<void>, delay = 1000) {
  let current = initial
  for (let i = 0; !signal.aborted; i++) {
    update(current)
    if (current.detectionStatus === 'SUCCEEDED') return refresh()
    if (current.detectionStatus === 'FAILED') return
    if (i === 60) throw new Error('检测仍在排队或执行，已暂停自动查询。')
    await new Promise<void>(resolve => {
      const timer = setTimeout(() => { signal.removeEventListener('abort', cancel); resolve() }, delay)
      function cancel() { clearTimeout(timer); resolve() }
      signal.addEventListener('abort', cancel, { once: true })
    })
    if (signal.aborted) return
    current = await read(initial.batchId, signal)
  }
}
