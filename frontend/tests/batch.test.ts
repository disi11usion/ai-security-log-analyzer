import { expect, test } from 'bun:test'
import { followBatch, submission, type Receipt } from '../src/features/ingestion/batch'

const pending: Receipt = {
  batchId: 'original', received: 3, accepted: 2, rejected: 0, duplicate: 1,
  detectionStatus: 'PENDING', errorCode: null, alertsUpdated: null, counted: null, tooLate: null, futureEvents: null, canRetry: false,
}

test('retry uses the captured UUID and a new submission gets its own UUID', async () => {
  const keys: string[] = []
  const send = async (key: string) => {
    keys.push(key)
    if (keys.length === 1) throw Error('connection lost')
  }
  const retry = submission(send)
  await expect(retry()).rejects.toThrow()
  await retry()
  await submission(send)()
  expect(keys[0]).toMatch(/^[0-9a-f-]{36}$/)
  expect(keys[0]).toBe(keys[1])
  expect(keys[2]).not.toBe(keys[1])
})

test('failed read can resume without importing again and success refreshes exactly once', async () => {
  const states: string[] = []
  const phases = ['RUNNING', 'SUCCEEDED'] as const
  let reads = 0, refreshed = 0
  const read = async (id: string) => {
    expect(id).toBe(pending.batchId)
    if (++reads === 1) throw Error('offline')
    return { ...pending, detectionStatus: phases[reads-2] }
  }
  const run = () => followBatch(pending, new AbortController().signal, read,
    value => states.push(value.detectionStatus), async () => { refreshed++ }, 0)
  await expect(run()).rejects.toThrow('offline')
  await run()
  expect(states).toEqual(['PENDING','PENDING','RUNNING','SUCCEEDED'])
  expect(refreshed).toBe(1)
})

test('terminal failure stops polling and does not refresh alerts', async () => {
  let reads = 0
  await followBatch(pending, new AbortController().signal, async () => {
    reads++
    return { ...pending, detectionStatus: 'FAILED' }
  }, () => {}, async () => { throw Error('unexpected refresh') }, 0)
  expect(reads).toBe(1)
})

test('unmount cancels the timer and ignores in-flight responses', async () => {
  for (const duringRead of [false, true]) {
    const control = new AbortController()
    let reads = 0, updates = 0
    const work = followBatch(pending, control.signal, async () => {
      reads++
      control.abort()
      return pending
    }, () => { updates++ }, async () => {}, 0)
    if (!duringRead) control.abort()
    await work
    expect(reads).toBe(Number(duringRead))
    expect(updates).toBe(1)
  }
})

test('polling is bounded', async () => {
  let reads = 0
  await expect(followBatch(pending, new AbortController().signal, async () => {
    reads++
    return pending
  }, () => {}, async () => {}, 0)).rejects.toThrow('暂停')
  expect(reads).toBe(60)
})
