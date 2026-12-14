import { useMutation, useQueryClient } from '@tanstack/react-query'
import { sessionEpoch } from '../../app/query-client'
import type { Receipt } from './batch'
import { saveReceipt } from './batch-queries'

export function useImport<T extends Receipt>() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (send: () => Promise<T>) => send(),
    retry: false, networkMode: 'always', gcTime: 0,
    onMutate: () => sessionEpoch(),
    onSuccess: (receipt, _, epoch) => saveReceipt(client, receipt, epoch),
  })
}
