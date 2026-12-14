import { useCallback } from 'react'
import { Button } from '@heroui/react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowDownToLine, Terminal } from 'lucide-react'
import { QueryFailure } from '../../shared/ui/page'
import { submission } from './batch'
import { BatchStatus } from './BatchStatus'
import { alertsKey } from '../alerts/useAlertCatalog'
import { logExplorerKey } from '../logs/log-api'
import { importSample } from './ingestion-api'

export function useRefreshImports() {
  const client = useQueryClient()
  return useCallback(async () => {
    await Promise.all([alertsKey, logExplorerKey].map(queryKey => client.invalidateQueries({ queryKey })))
  }, [client])
}

export function SampleImport() {
  const refresh = useRefreshImports()
  const sample = useMutation({ mutationFn: (send: () => ReturnType<typeof importSample>) => send(), retry: false, onSuccess: refresh })
  return (
    <div className="stack-sm">
      <div className="spotlight">
        <span className="tile"><Terminal size={21} aria-hidden /></span>
        <div className="highlight">
          <h3>SSH 登录失败样本</h3>
          <p>导入 5 条合成日志，触发一条告警。重复导入会自动去重。</p>
        </div>
        <Button onPress={() => sample.mutate(submission(importSample))} isPending={sample.isPending}>
          <ArrowDownToLine size={16} aria-hidden />{sample.isPending ? '正在导入' : '导入样本'}
        </Button>
      </div>
      {sample.isSuccess && <BatchStatus receipt={sample.data} refresh={refresh} />}
      {sample.isError && <QueryFailure error={sample.error} retryLabel="重试原导入" retry={() => sample.mutate(sample.variables)} />}
    </div>
  )
}
