import { Button, Drawer, Spinner, Table } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  type ColumnDef, type SortingState, flexRender, getCoreRowModel, getSortedRowModel, useReactTable,
} from '@tanstack/react-table'
import { Activity, ArrowDownToLine, ArrowUpRight, CircleAlert, FileSearch, RefreshCw, ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { getAlert, importSample, listAlerts, type SecurityAlert } from './demo-api'
import { SshTextImport } from './SshTextImport'

const alertsKey = ['alerts']
const emptyAlerts: SecurityAlert[] = []
const utc = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'UTC', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
})
const formatTime = (value: string) => utc.format(new Date(value))

const compactHiddenColumns = new Set(['sourceKey', 'windowStart', 'hitCount'])

const columns: ColumnDef<SecurityAlert>[] = [
  { accessorKey: 'ruleCode', header: '规则', cell: ({ row }) => <span className="rule-code">{row.original.ruleCode}</span> },
  { accessorKey: 'sourceKey', header: '来源', cell: ({ row }) => <code>{row.original.sourceKey}</code> },
  { accessorKey: 'sourceIp', header: '源 IP', cell: ({ row }) => <code>{row.original.sourceIp}</code> },
  { id: 'windowStart', header: '检测窗口起点（UTC）',
    accessorFn: ({ windowStart }) => Date.parse(windowStart),
    cell: ({ row }) => <time dateTime={row.original.windowStart}>{formatTime(row.original.windowStart)}</time> },
  { accessorKey: 'hitCount', header: '命中次数', cell: ({ row }) => <strong>{row.original.hitCount}</strong> },
  { id: 'details', header: '操作', enableSorting: false },
]

export function App() {
  const [selected, setSelected] = useState<SecurityAlert | null>(null)
  const [sorting, setSorting] = useState<SortingState>([{ id: 'windowStart', desc: true }])
  const queryClient = useQueryClient()
  const alerts = useQuery({ queryKey: alertsKey, queryFn: ({ signal }) => listAlerts(signal) })
  const sample = useMutation({
    mutationFn: importSample,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: alertsKey }),
  })
  const data = alerts.data ?? emptyAlerts
  const sort = sorting[0]
  const table = useReactTable({
    data, columns, getRowId: (row) => row.id, state: { sorting },
    getCoreRowModel: getCoreRowModel(), getSortedRowModel: getSortedRowModel(),
  })

  return (
    <>
      <header className="site-header">
        <div className="shell flex items-center justify-between gap-4">
          <div className="flex items-center gap-3"><span className="brand-icon"><ShieldCheck size={21} aria-hidden /></span><span className="brand">安全日志分析</span></div>
          <span className="local-label"><span />本地演示</span>
        </div>
      </header>
      <main className="shell workspace">
        <section className="intro">
          <h1>告警工作台</h1>
          <p>调查 SSH 认证失败告警，并追溯触发规则的日志证据。</p>
        </section>
        <section className="sample-panel" aria-label="合成样本">
          <span className="sample-icon"><Activity size={23} aria-hidden /></span>
          <div className="grow">
            <h2>SSH 失败样本</h2>
            <p>导入同一检测窗口内的 5 条合成日志。重复导入会自动去重。</p>
          </div>
          <Button className="import-button" onPress={() => sample.mutate()} isPending={sample.isPending}>
            {sample.isPending ? <Spinner size="sm" /> : <ArrowDownToLine size={17} aria-hidden />}
            {sample.isPending ? '正在导入' : '导入示例'}
          </Button>
        </section>
        {sample.isSuccess && <p className="notice success" role="status">导入完成，新增 {sample.data.accepted} 条，重复 {sample.data.duplicate} 条。</p>}
        {sample.isError && <p className="notice error" role="alert">{sample.error.message}</p>}
        <SshTextImport onImported={() => queryClient.invalidateQueries({ queryKey: alertsKey })} />
        <section className="alerts-panel" aria-labelledby="alerts-title">
          <div className="panel-heading">
            <div><h2 id="alerts-title">告警列表</h2><p>{alerts.data ? `当前显示 ${data.length} 条告警` : '按规则、来源和检测窗口查看告警'}</p></div>
            <Button variant="outline" onPress={() => void alerts.refetch()} isDisabled={alerts.isFetching}>
              <RefreshCw size={16} aria-hidden />刷新
            </Button>
          </div>
          {alerts.isPending && <p className="table-state" role="status"><Spinner size="sm" />正在加载告警</p>}
          {alerts.isError && <p className="table-state error" role="alert"><CircleAlert size={18} aria-hidden />{alerts.error.message}</p>}
          {alerts.isSuccess && (
            <Table variant="secondary" className="alert-table">
              <Table.ScrollContainer>
                <Table.Content aria-label="告警列表"
                  sortDescriptor={sort && { column: sort.id, direction: sort.desc ? 'descending' : 'ascending' }}
                  onSortChange={({ column, direction }) => setSorting([{ id: String(column), desc: direction === 'descending' }])}>
                  <Table.Header>
                    {table.getFlatHeaders().map((header) => (
                      <Table.Column key={header.id} id={header.id} isRowHeader={header.id === 'ruleCode'} allowsSorting={header.column.getCanSort()}
                        className={compactHiddenColumns.has(header.id) ? 'compact-hidden' : undefined}>
                        {({ sortDirection }) => header.column.getCanSort()
                          ? <Table.SortableColumnHeader sortDirection={sortDirection}>{flexRender(header.column.columnDef.header, header.getContext())}</Table.SortableColumnHeader>
                          : flexRender(header.column.columnDef.header, header.getContext())}
                      </Table.Column>
                    ))}
                  </Table.Header>
                  <Table.Body renderEmptyState={() => (
                    <div className="empty"><FileSearch size={26} aria-hidden /><p>暂无告警</p><span>导入上方的 SSH 失败样本即可生成一条告警。</span></div>
                  )}>
                    {table.getRowModel().rows.map((row) => (
                      <Table.Row key={row.id} id={row.id}>
                        {row.getVisibleCells().map((cell) => (
                          <Table.Cell key={cell.id} className={compactHiddenColumns.has(cell.column.id) ? 'compact-hidden' : undefined}>
                            {cell.column.id === 'details'
                              ? <Button variant="ghost" size="sm" onPress={() => setSelected(row.original)}>查看证据<ArrowUpRight size={15} aria-hidden /></Button>
                              : flexRender(cell.column.columnDef.cell, cell.getContext())}
                          </Table.Cell>
                        ))}
                      </Table.Row>
                    ))}
                  </Table.Body>
                </Table.Content>
              </Table.ScrollContainer>
            </Table>
          )}
        </section>
      </main>
      <Drawer>
        <Drawer.Backdrop isOpen={selected !== null} onOpenChange={(open) => { if (!open) setSelected(null) }}>
          <Drawer.Content placement="right">
            <Drawer.Dialog className="evidence-dialog">
              <Drawer.CloseTrigger aria-label="关闭证据详情" />
              <Drawer.Header><Drawer.Heading>告警证据</Drawer.Heading></Drawer.Header>
              <Drawer.Body>{selected && <Evidence alert={selected} />}</Drawer.Body>
            </Drawer.Dialog>
          </Drawer.Content>
        </Drawer.Backdrop>
      </Drawer>
    </>
  )
}

function Evidence({ alert }: { alert: SecurityAlert }) {
  const detail = useQuery({ queryKey: [...alertsKey, alert.id], queryFn: ({ signal }) => getAlert(alert.id, signal) })
  const current = detail.data?.alert ?? alert

  return (
    <>
      <dl className="evidence-summary">
        <div><dt>规则</dt><dd>{current.ruleCode}</dd></div>
        <div><dt>来源</dt><dd>{current.sourceKey}</dd></div>
        <div><dt>源 IP</dt><dd>{current.sourceIp}</dd></div>
        <div><dt>命中次数</dt><dd>{current.hitCount}</dd></div>
        <div className="col-span-2"><dt>检测窗口起点（UTC）</dt><dd>{formatTime(current.windowStart)}</dd></div>
      </dl>
      {detail.isPending && <p className="table-state" role="status"><Spinner size="sm" />正在加载证据</p>}
      {detail.isError && (
        <div><p className="notice error" role="alert">{detail.error.message}</p><Button variant="outline" onPress={() => void detail.refetch()}>重试</Button></div>
      )}
      {detail.isSuccess && (
        <>
          <h3 className="evidence-heading">日志记录（{detail.data.evidence.length} 条）</h3>
          {detail.data.evidence.length < current.hitCount && <p className="muted">本次返回 {detail.data.evidence.length} 条，共命中 {current.hitCount} 条。</p>}
          {detail.data.evidence.length > 0 && (
            <ol className="evidence-list">
              {detail.data.evidence.map((event) => (
                <li key={event.id}><code>{event.externalEventId ?? event.id}</code><time dateTime={event.eventTime}>{formatTime(event.eventTime)} UTC</time></li>
              ))}
            </ol>
          )}
        </>
      )}
    </>
  )
}
