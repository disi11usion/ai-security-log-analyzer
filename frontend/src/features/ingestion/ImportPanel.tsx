import { Button, Tabs } from '@heroui/react'
import { useQueryClient } from '@tanstack/react-query'
import { rereadBatch } from './batch-queries'
import { useState } from 'react'
import { BatchStatus } from './BatchStatus'
import { SampleImport } from './SampleImport'
import { NginxTextImport } from './NginxTextImport'
import { SshTextImport } from './SshTextImport'

export function ImportPanel() {
  const client = useQueryClient()
  const [batchId, setBatchId] = useState('')
  const [lookup, setLookup] = useState('')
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
      <Tabs.Panel id="ssh" shouldForceMount><SshTextImport /></Tabs.Panel>
      <Tabs.Panel id="nginx" shouldForceMount><NginxTextImport /></Tabs.Panel>
      <Tabs.Panel id="batch">
        <form className="form" onSubmit={event => {
          event.preventDefault()
          const id = batchId.trim().toLowerCase()
          rereadBatch(client, id)
          setLookup(id)
        }}>
          <label className="field">批次 ID
            <input value={batchId} required pattern="[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"
              placeholder="输入接收回执中的 UUID" onChange={event => setBatchId(event.target.value)} />
          </label>
          <Button type="submit">查询检测进度</Button>
        </form>
        {lookup && <BatchStatus key={lookup} id={lookup} />}
      </Tabs.Panel>
    </Tabs>
  )
}
