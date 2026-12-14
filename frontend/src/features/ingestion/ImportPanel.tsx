import { Button, Tabs } from '@heroui/react'
import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { request } from '../../shared/api/demo-client'
import { QueryFailure } from '../../shared/ui/page'
import { BatchStatus } from './BatchStatus'
import type { Receipt } from './batch'
import { SampleImport, useRefreshImports } from './SampleImport'
import { NginxTextImport } from './NginxTextImport'
import { SshTextImport } from './SshTextImport'

export function ImportPanel() {
  const onImported = useRefreshImports()
  const [batchId, setBatchId] = useState('')
  const lookup = useMutation({ mutationFn: (id: string) => request<Receipt>('/batches/' + encodeURIComponent(id)) })
  return (
    <Tabs className="import-tabs" aria-label="导入方式">
      <Tabs.ListContainer>
        <Tabs.List aria-label="导入方式">
          <Tabs.Tab id="sample">示例样本<Tabs.Indicator /></Tabs.Tab>
          <Tabs.Tab id="ssh">SSH 文本<Tabs.Indicator /></Tabs.Tab>
          <Tabs.Tab id="nginx">Nginx 文本<Tabs.Indicator /></Tabs.Tab>
          <Tabs.Tab id="batch">批次查询<Tabs.Indicator /></Tabs.Tab>
        </Tabs.List>
      </Tabs.ListContainer>
      <Tabs.Panel id="sample" shouldForceMount>
        <SampleImport />
      </Tabs.Panel>
      <Tabs.Panel id="ssh" shouldForceMount><SshTextImport onImported={onImported} /></Tabs.Panel>
      <Tabs.Panel id="nginx" shouldForceMount><NginxTextImport onImported={onImported} /></Tabs.Panel>
      <Tabs.Panel id="batch">
        <form className="form" onSubmit={event => {
          event.preventDefault()
          if (!lookup.isPending) lookup.mutate(batchId.trim())
        }}>
          <label className="field">批次 ID
            <input value={batchId} required pattern="[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"
              placeholder="输入接收回执中的 UUID" onChange={event => setBatchId(event.target.value)} />
          </label>
          <Button type="submit" isPending={lookup.isPending}>查询检测进度</Button>
        </form>
        {lookup.isError && <QueryFailure error={lookup.error} retry={() => lookup.mutate(lookup.variables)} />}
        {lookup.data && <BatchStatus key={lookup.data.batchId} receipt={lookup.data} refresh={onImported} />}
      </Tabs.Panel>
    </Tabs>
  )
}
