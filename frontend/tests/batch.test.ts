import { expect, test } from 'bun:test'
import { submission, type Receipt } from '../src/features/ingestion/batch'
import { QueryClient, QueryObserver } from '@tanstack/react-query'
import { queryClient, sessionEpoch, clearSession } from '../src/app/query-client'
import { HttpError, NetworkError } from '../src/shared/api/http-client'
import { batchOptions, batchKey, interval, retryRead, rereadBatch, saveReceipt, type Tracked } from '../src/features/ingestion/batch-queries'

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


test('adaptive delay, terminal and hard deadline', () => {
  const tracked = { receipt: pending, started: 0 }
  const running = { ...tracked, receipt: {...pending, detectionStatus: 'RUNNING' as const} }
  expect(interval(tracked, 1)).toBe(2000)
  expect(interval(running, 1)).toBe(1000)
  expect(interval(tracked, 30000)).toBe(5000)
  expect(interval(running, 119999)).toBe(5000)
  expect(interval(running, 120000)).toBe(false)
  for (const status of ['SUCCEEDED','FAILED'] as const)
    expect(interval({receipt:{...pending,detectionStatus:status},started:0}, 1)).toBe(false)
})

test('transient errors retry twice, cancellation and permission errors stop', () => {
  for (const error of [new NetworkError(), new DOMException('', 'TimeoutError'), ...[502,503,504].map(n=>new HttpError(n))]) {
    expect([0,1,2].map(n=>retryRead(n,error))).toEqual([true,true,false])
  }
  for (const status of [400,401,403,404,409,429]) expect(retryRead(0,new HttpError(status))).toBeFalse()
  expect(retryRead(0,new DOMException('', 'AbortError'))).toBeFalse()
})

test('cached receipt prevents immediate duplicate GET and admin retry resets tracking', () => {
  const client = new QueryClient()
  const key = batchKey(pending.batchId)
  saveReceipt(client,{...pending,detectionStatus:'FAILED',canRetry:true})
  saveReceipt(client,pending)
  const observer = new QueryObserver(client,batchOptions(client,pending.batchId))
  const off = observer.subscribe(()=>{})
  expect(observer.getCurrentResult().fetchStatus).toBe('idle')
  expect(client.getQueryData<Tracked>(key)?.receipt).toEqual(pending)
  off()
  client.clear()
})

test('read failure only retries GET, shared transition refreshes catalogs and analysis histories once', async () => {
  const client = new QueryClient()
  const calls: string[] = []
  const original = globalThis.fetch
  try {
    globalThis.fetch = (async (_,init) => {
      calls.push(init?.method ?? 'GET')
      return calls.length<=3 ? new Response(null,{status:503}) : Response.json({...pending,detectionStatus:'SUCCEEDED'})
    }) as typeof fetch
    for (const k of ['alerts','log-explorer','knowledge']) client.setQueryData([k,'item'],1)
    client.setQueryData(['alert-analysis','a','history',0],1)
    client.setQueryData(['alert-analysis','a','detail','b'],1)
    saveReceipt(client,pending)
    const options = {...batchOptions(client,pending.batchId),staleTime:0,retryDelay:0}
    await expect(client.fetchQuery(options)).rejects.toThrow()
    expect(calls).toEqual(['GET','GET','GET'])
    await Promise.all([client.fetchQuery(options),client.fetchQuery(options)])
    expect(calls).toHaveLength(4)
    expect(client.getQueryState(['alerts','item'])?.isInvalidated).toBeTrue()
    expect(client.getQueryState(['log-explorer','item'])?.isInvalidated).toBeTrue()
    expect(client.getQueryState(['knowledge','item'])?.isInvalidated).toBeFalse()
    expect(client.getQueryState(['alert-analysis','a','history',0])?.isInvalidated).toBeTrue()
    expect(client.getQueryState(['alert-analysis','a','detail','b'])?.isInvalidated).toBeFalse()
    client.setQueryData(['alerts','item'],2)
    await client.fetchQuery(options)
    expect(client.getQueryState(['alerts','item'])?.isInvalidated).toBeFalse()
  } finally { globalThis.fetch=original; client.clear() }
})

test('last observer unmount aborts transport', () => {
  const client = new QueryClient()
  const original = globalThis.fetch
  let signal: AbortSignal | null | undefined
  try {
    globalThis.fetch = ((_,init) => new Promise((_,reject) => {
      signal=init?.signal
      signal?.addEventListener('abort',()=>reject(signal?.reason))
    })) as typeof fetch
    const observer = new QueryObserver(client,batchOptions(client,pending.batchId))
    const off = observer.subscribe(()=>{})
    expect(signal?.aborted).toBeFalse()
    off()
    expect(signal?.aborted).toBeTrue()
  } finally { globalThis.fetch=original; client.clear() }
})

test('logout and account switch discard sensitive data and late mutation receipts', () => {
  queryClient.setQueryData(['auth','me'],{username:'a',roles:['ADMIN']})
  const epoch=sessionEpoch()
  saveReceipt(queryClient,pending)
  queryClient.setQueryData(['analyses','private'],1)
  clearSession()
  queryClient.setQueryData(['auth','me'],{username:'b',roles:['ANALYST']})
  saveReceipt(queryClient,pending,epoch)
  expect(queryClient.getQueriesData({queryKey:['ingestion']})).toEqual([])
  expect(queryClient.getQueryData(['analyses','private'])).toBeUndefined()
  queryClient.clear()
})

test('captured submission keeps original content across edits', async () => {
  let field='original'
  const capture=(value:string)=>submission(async key=>[value,key])
  const retry=capture(field)
  field='edited'
  expect(await retry()).toEqual(await retry())
  expect((await retry())[0]).toBe('original')
  expect((await capture(field)())[0]).toBe('edited')
})

test('manual lookup after deadline resumes GET and a failed task leaves alerts alone', async () => {
  const client = new QueryClient()
  const original = globalThis.fetch
  let reads = 0
  try {
    globalThis.fetch = (async (url, init) => {
      expect(String(url)).toEndWith('/batches/original')
      expect(init?.method ?? 'GET').toBe('GET')
      reads++
      return Response.json({ ...pending, detectionStatus: 'FAILED', canRetry: true })
    }) as typeof fetch
    client.setQueryData(['alerts'], 1)
    const options = batchOptions(client, pending.batchId)
    client.setQueryData<Tracked>(options.queryKey, { receipt: pending, started: 1 })
    const observer = new QueryObserver(client, options)
    const off = observer.subscribe(() => {})
    await expect(client.fetchQuery({ ...options, staleTime: 0 })).rejects.toThrow('暂停')
    expect(reads).toBe(0)
    rereadBatch(client, pending.batchId)
    await client.fetchQuery({ ...options, staleTime: 0 })
    expect(reads).toBe(1)
    expect(observer.getCurrentResult().data?.receipt.detectionStatus).toBe('FAILED')
    expect(client.getQueryState(['alerts'])?.isInvalidated).toBeFalse()
    off()
  } finally { globalThis.fetch = original; client.clear() }
})
