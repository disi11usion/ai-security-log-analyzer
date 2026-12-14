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
