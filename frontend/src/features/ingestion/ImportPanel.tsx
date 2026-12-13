import { Tabs } from '@heroui/react'
import { SampleImport, useRefreshImports } from './SampleImport'
import { NginxTextImport } from './NginxTextImport'
import { SshTextImport } from './SshTextImport'

export function ImportPanel() {
  const onImported = useRefreshImports()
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
        <SampleImport />
      </Tabs.Panel>
      <Tabs.Panel id="ssh" shouldForceMount><SshTextImport onImported={onImported} /></Tabs.Panel>
      <Tabs.Panel id="nginx" shouldForceMount><NginxTextImport onImported={onImported} /></Tabs.Panel>
    </Tabs>
  )
}
