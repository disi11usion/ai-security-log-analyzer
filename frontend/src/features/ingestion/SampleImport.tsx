import { useImport } from './useImport'
import { Button } from '@heroui/react'
import { ArrowDownToLine, Terminal } from 'lucide-react'
import { QueryFailure } from '../../shared/ui/page'
import { submission } from './batch'
import { BatchStatus } from './BatchStatus'
import { importSample } from './ingestion-api'

export function SampleImport() {
  const sample = useImport<Awaited<ReturnType<typeof importSample>>>()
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
      {sample.isSuccess && <BatchStatus id={sample.data.batchId} />}
      {sample.isError && <QueryFailure error={sample.error} retryLabel="重试原导入" retry={() => sample.mutate(sample.variables)} />}
    </div>
  )
}
