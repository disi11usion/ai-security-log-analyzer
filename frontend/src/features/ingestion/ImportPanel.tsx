import { Button, Spinner, Tabs } from '@heroui/react'
import { useMutation } from '@tanstack/react-query'
import { ArrowDownToLine } from 'lucide-react'
import { Notice } from '../../shared/ui/page'
import { importSample } from './ingestion-api'
import { NginxTextImport } from './NginxTextImport'
import { SshTextImport } from './SshTextImport'

export function ImportPanel({ onImported }: { onImported: () => Promise<void> }) {
  const sample = useMutation({ mutationFn: importSample, onSuccess: onImported })

  return (
    <Tabs className="import-tabs" aria-label="导入方式">
      <Tabs.ListContainer>
        <Tabs.List aria-label="导入方式">
          <Tabs.Tab id="sample">示例样本<Tabs.Indicator /></Tabs.Tab>
          <Tabs.Tab id="ssh">SSH 文本<Tabs.Indicator /></Tabs.Tab>
          <Tabs.Tab id="nginx">Nginx 文本<Tabs.Indicator /></Tabs.Tab>
        </Tabs.List>
      </Tabs.ListContainer>
      <Tabs.Panel id="sample" shouldForceMount>
        <div className="stack">
          <div className="sample-card">
            <h3>SSH 登录失败样本</h3>
            <p className="muted">5 条合成的 SSH 失败记录，落在同一个检测窗口内。重复导入会按事件 ID 去重，不会重复计数。</p>
            <div>
              <Button onPress={() => sample.mutate()} isPending={sample.isPending}>
                {sample.isPending ? <Spinner size="sm" /> : <ArrowDownToLine size={16} aria-hidden />}
                {sample.isPending ? '正在导入' : '导入样本'}
              </Button>
            </div>
          </div>
          {sample.isSuccess && <Notice tone="ok">导入完成：新增 {sample.data.accepted} 条，重复 {sample.data.duplicate} 条。</Notice>}
          {sample.isError && <Notice tone="error">{sample.error.message}</Notice>}
        </div>
      </Tabs.Panel>
      <Tabs.Panel id="ssh" shouldForceMount><SshTextImport onImported={onImported} /></Tabs.Panel>
      <Tabs.Panel id="nginx" shouldForceMount><NginxTextImport onImported={onImported} /></Tabs.Panel>
    </Tabs>
  )
}
