import { Button } from '@heroui/react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowDownToLine, Terminal } from 'lucide-react'
import { Notice } from '../../shared/ui/page'
import { alertsKey } from '../alerts/useAlertCatalog'
import { logExplorerKey } from '../logs/log-api'
import { importSample } from './ingestion-api'

export function useRefreshImports() {
  const client = useQueryClient()
  return async () => {
    await Promise.all([alertsKey, logExplorerKey].map(queryKey => client.invalidateQueries({ queryKey })))
  }
}

export function SampleImport() {
  const sample = useMutation({ mutationFn: importSample, onSuccess: useRefreshImports() })
  return (
    <div className="stack-sm">
      <div className="spotlight">
        <span className="tile"><Terminal size={21} aria-hidden /></span>
        <div className="highlight">
          <h3>SSH 登录失败样本</h3>
          <p>导入 5 条合成日志，触发一条告警。重复导入会自动去重。</p>
        </div>
        <Button onPress={() => sample.mutate()} isPending={sample.isPending}>
          <ArrowDownToLine size={16} aria-hidden />{sample.isPending ? '正在导入' : '导入样本'}
        </Button>
      </div>
      {sample.isSuccess && <Notice tone="ok">导入完成，新增 {sample.data.accepted} 条，重复 {sample.data.duplicate} 条。</Notice>}
      {sample.isError && <Notice tone="error">{sample.error.message}</Notice>}
    </div>
  )
}
