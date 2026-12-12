import { Button, Drawer, Table } from '@heroui/react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import {
  type ColumnDef, type SortingState, flexRender, getCoreRowModel, getSortedRowModel, useReactTable,
} from '@tanstack/react-table'
import { FileSearch, Plus, RefreshCw } from 'lucide-react'
import { useMemo, useState } from 'react'
import { getAlert, listAlerts, listDetectionRules, type DetectionRule, type SecurityAlert } from './alert-api'
import { AlertAnalysis } from '../analysis/AlertAnalysis'
import { ImportPanel } from '../ingestion/ImportPanel'
import { formatTime } from '../../shared/time/format-time'
import { Empty, Loading, Notice, PageHeader, Pager, QueryFailure } from '../../shared/ui/page'
import { logExplorerKey } from '../logs/log-api'

const alertsKey = ['alerts']
type AlertRow = SecurityAlert & { rule?: DetectionRule }
type Level = DetectionRule['severity'] | 'UNKNOWN'
const compactHiddenColumns = new Set(['sourceKey', 'windowStart', 'severity'])
const severityLabels: Record<Level, string> = { HIGH: '高', MEDIUM: '中', UNKNOWN: '未知' }
const levelOf = (row: AlertRow): Level => row.rule?.severity ?? 'UNKNOWN'

// The threshold tick sits at one third of the track, so up to 3× threshold stays readable.
const THRESHOLD_POSITION = 1 / 3

function HitMeter({ row }: { row: AlertRow }) {
  const threshold = row.rule?.threshold
  if (!threshold) return <strong className="num">{row.hitCount}</strong>
  const fill = Math.min(row.hitCount / threshold * THRESHOLD_POSITION, 1)
  return (
    <div className="meter" data-level={levelOf(row)}>
      <div className="meter-track" role="img" aria-label={`命中 ${row.hitCount} 次，阈值 ${threshold} 次`}>
        <span className="meter-fill" style={{ width: `${fill * 100}%` }} />
        <span className="meter-tick" style={{ left: `${THRESHOLD_POSITION * 100}%` }} />
      </div>
      <span className="meter-label"><strong>{row.hitCount}</strong> / {threshold}</span>
    </div>
  )
}

const columns: ColumnDef<AlertRow>[] = [
  { accessorKey: 'ruleCode', header: '规则', cell: ({ row }) => (
    <div><span className="rule-name">{row.original.rule?.name ?? row.original.ruleCode}</span><span className="rule-code">{row.original.ruleCode}</span></div>
  ) },
  { id: 'severity', header: '严重度', accessorFn: row => row.rule?.severity,
    cell: ({ row }) => <span className="severity" data-level={levelOf(row.original)}>{severityLabels[levelOf(row.original)]}</span> },
  { accessorKey: 'sourceIp', header: '源 IP', cell: ({ row }) => <code>{row.original.sourceIp}</code> },
  { accessorKey: 'sourceKey', header: '来源', cell: ({ row }) => <code>{row.original.sourceKey}</code> },
  { id: 'windowStart', header: '窗口起点（UTC）',
    accessorFn: ({ windowStart }) => Date.parse(windowStart),
    cell: ({ row }) => <time dateTime={row.original.windowStart}>{formatTime(row.original.windowStart)}</time> },
  { accessorKey: 'hitCount', header: '命中 / 阈值', cell: ({ row }) => <HitMeter row={row.original} /> },
  { id: 'details', header: '', enableSorting: false },
]

export function AlertWorkspace() {
  const [selected, setSelected] = useState<string | null>(null)
  const [importing, setImporting] = useState(false)
  const [sorting, setSorting] = useState<SortingState>([{ id: 'windowStart', desc: true }])
  const queryClient = useQueryClient()
  const alerts = useQuery({ queryKey: alertsKey, queryFn: ({ signal }) => listAlerts(signal) })
  const refreshImportedData = () => Promise.all([
    queryClient.invalidateQueries({ queryKey: alertsKey }),
    queryClient.invalidateQueries({ queryKey: logExplorerKey }),
  ]).then(() => undefined)
  const rules = useQuery({
    queryKey: ['detection-rules'],
    queryFn: ({ signal }) => listDetectionRules(signal),
    staleTime: Infinity,
  })
  const data = useMemo(() => {
    const byCode = new Map(rules.data?.map(rule => [rule.code, rule]))
    return alerts.data?.map(alert => ({ ...alert, rule: byCode.get(alert.ruleCode) })) ?? []
  }, [alerts.data, rules.data])
  const tally = useMemo(() => ({
    high: data.filter(row => row.rule?.severity === 'HIGH').length,
    medium: data.filter(row => row.rule?.severity === 'MEDIUM').length,
    sources: new Set(data.map(row => row.sourceIp)).size,
  }), [data])
  const selectedAlert = data.find(alert => alert.id === selected)
  const sort = sorting[0]
  const table = useReactTable({
    data, columns, getRowId: (row) => row.id, state: { sorting },
    getCoreRowModel: getCoreRowModel(), getSortedRowModel: getSortedRowModel(),
  })

  return (
    <>
      <main className="page">
        <PageHeader
          title="告警"
          description="规则命中后生成的告警。打开一条告警，可以追溯触发它的日志证据，并发起 Mock 分析。"
          actions={<>
            <Button variant="outline" onPress={() => { void alerts.refetch(); if (rules.isError) void rules.refetch() }} isDisabled={alerts.isFetching}>
              <RefreshCw size={16} aria-hidden />刷新
            </Button>
            <Button onPress={() => setImporting(true)}><Plus size={16} aria-hidden />导入日志</Button>
          </>}
        />

        {alerts.isSuccess && (
          <dl className="tally" aria-label="告警概况">
            <div><dt>告警总数</dt><dd>{data.length}</dd></div>
            <div className="is-high"><dt>高严重度</dt><dd>{tally.high}</dd></div>
            <div className="is-medium"><dt>中严重度</dt><dd>{tally.medium}</dd></div>
            <div><dt>涉及源 IP</dt><dd>{tally.sources}</dd></div>
          </dl>
        )}

        <section className="panel" aria-label="告警列表">
          {rules.isError && <div className="panel-body"><Notice tone="error">规则名称和严重度加载失败，请刷新后重试。</Notice></div>}
          {alerts.isPending && <Loading label="正在加载告警" />}
          {alerts.isError && <QueryFailure error={alerts.error} retry={alerts.refetch} />}
          {alerts.isSuccess && (
            <Table variant="secondary" className="data-table">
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
                          : <span className="sr-only">操作</span>}
                      </Table.Column>
                    ))}
                  </Table.Header>
                  <Table.Body renderEmptyState={() => (
                    <Empty icon={<FileSearch size={26} aria-hidden />} title="还没有告警"
                      hint="点击右上角的“导入日志”，导入 SSH 登录失败样本即可生成第一条告警。" />
                  )}>
                    {table.getRowModel().rows.map((row) => (
                      <Table.Row key={row.id} id={row.id} data-severity={levelOf(row.original)}>
                        {row.getVisibleCells().map((cell) => (
                          <Table.Cell key={cell.id} className={compactHiddenColumns.has(cell.column.id) ? 'compact-hidden' : undefined}>
                            {cell.column.id === 'details'
                              ? <Button variant="outline" size="sm" onPress={() => setSelected(row.original.id)}
                                  aria-label={`调查告警 ${row.original.rule?.name ?? row.original.ruleCode} ${row.original.sourceIp}`}>调查</Button>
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
            <Drawer.Dialog className="side-dialog">
              <Drawer.CloseTrigger aria-label="关闭告警详情" />
              <Drawer.Header><Drawer.Heading>告警调查</Drawer.Heading></Drawer.Header>
              <Drawer.Body>{selectedAlert && <Evidence key={selectedAlert.id} alert={selectedAlert} />}</Drawer.Body>
            </Drawer.Dialog>
          </Drawer.Content>
        </Drawer.Backdrop>
      </Drawer>

      <Drawer>
        <Drawer.Backdrop isOpen={importing} onOpenChange={setImporting}>
          <Drawer.Content placement="right">
            <Drawer.Dialog className="side-dialog">
              <Drawer.CloseTrigger aria-label="关闭导入" />
              <Drawer.Header><Drawer.Heading>导入日志</Drawer.Heading></Drawer.Header>
              <Drawer.Body><ImportPanel onImported={refreshImportedData} /></Drawer.Body>
            </Drawer.Dialog>
          </Drawer.Content>
        </Drawer.Backdrop>
      </Drawer>
    </>
  )
}

function Evidence({ alert }: { alert: AlertRow }) {
  const [page, setPage] = useState(0)
  const detail = useQuery({ queryKey: [...alertsKey, alert.id, page], queryFn: ({ signal }) => getAlert(alert.id, page, signal) })
  const current = detail.data?.alert ?? alert
  const level = levelOf(alert)

  return (
    <>
      <div className="dossier-head" data-level={level}>
        <span className="severity" data-level={level}>{severityLabels[level]}严重度</span>
        <h2>{alert.rule?.name ?? current.ruleCode}</h2>
        <span className="rule-code">{current.ruleCode}</span>
      </div>
      <dl className="facts">
        <div><dt>源 IP</dt><dd><code>{current.sourceIp}</code></dd></div>
        <div><dt>来源</dt><dd><code>{current.sourceKey}</code></dd></div>
        <div><dt>命中次数</dt><dd>{current.hitCount}{alert.rule && ` 次（阈值 ${alert.rule.threshold}）`}</dd></div>
        <div><dt>检测窗口</dt><dd>{alert.rule ? `${alert.rule.windowMinutes} 分钟` : '—'}</dd></div>
        <div className="wide"><dt>窗口起点（UTC）</dt><dd>{formatTime(current.windowStart)}</dd></div>
      </dl>

      <section className="stack-sm" aria-label="日志证据">
        <div className="sub-head">
          <h3>日志证据 <span>（时间为 UTC）</span></h3>
          {detail.isSuccess && <span aria-live="polite">第 {page + 1} 页 · 本页 {detail.data.evidence.length} 条 · 共命中 {current.hitCount} 条</span>}
        </div>
        {detail.isPending && <Loading label="正在加载证据" />}
        {detail.isError && <QueryFailure error={detail.error} retry={detail.refetch} />}
        {detail.isSuccess && detail.data.evidence.length > 0 && (
          <ol className="timeline">
            {detail.data.evidence.map((event) => (
              <li key={event.id}>
                <time dateTime={event.eventTime}>{formatTime(event.eventTime)}</time>
                <code className="tape">{event.httpMethod ? `${event.httpMethod} ${event.requestPath}  ${event.httpStatus}` : event.externalEventId ?? event.id}</code>
              </li>
            ))}
          </ol>
        )}
        {detail.isSuccess && <Pager page={page} hasNext={detail.data.hasNext} change={setPage} label="证据" />}
      </section>

      <AlertAnalysis alertId={alert.id} />
    </>
  )
}
