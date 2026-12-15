import { Button, Drawer, Table } from '@heroui/react'
import { useQuery } from '@tanstack/react-query'
import { Link } from '@tanstack/react-router'
import {
  type ColumnDef, type SortingState, flexRender, getCoreRowModel, getSortedRowModel, useReactTable,
} from '@tanstack/react-table'
import { Activity, FileSearch, Globe, Plus, RefreshCw, Sparkles, Terminal } from 'lucide-react'
import { useMemo, useState } from 'react'
import { currentUserQuery } from '../auth/auth-api'
import { SampleImport } from '../ingestion/SampleImport'
import { alertsKey, useAlertCatalog, type AlertRow } from './useAlertCatalog'
import { getAlert, type DetectionRule } from './alert-api'
import { AlertAnalysis } from '../analysis/AlertAnalysis'
import { ImportPanel } from '../ingestion/ImportPanel'
import { formatTime } from '../../shared/time/format-time'
import { Empty, Loading, Notice, PageHeader, Pager, QueryFailure } from '../../shared/ui/page'

type Level = DetectionRule['severity'] | 'UNKNOWN'
const compactHiddenColumns = new Set(['sourceKey', 'windowStart', 'hitCount'])
const severityLabels: Record<Level, string> = { HIGH: '高危', MEDIUM: '中危', UNKNOWN: '未知' }
const levelOf = (row: AlertRow): Level => row.rule?.severity ?? 'UNKNOWN'

// The threshold tick sits at one third of the track, so up to 3× threshold stays readable.
const THRESHOLD_POSITION = 1 / 3

function HitMeter({ row }: { row: AlertRow }) {
  if (row.signal) return <strong className="num">Z {row.signal.score.toFixed(2)} / {row.signal.threshold}</strong>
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
  { accessorKey: 'sourceIp', header: '源 IP', cell: ({ row }) => <code>{row.original.sourceIp ?? '全部 IP'}</code> },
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
  const { data: user } = useQuery(currentUserQuery)
  const { alerts, rules, rows: data } = useAlertCatalog()
  const [filter, setFilter] = useState<Level | 'ALL'>('ALL')
  const visible = useMemo(() => filter === 'ALL' ? data : data.filter(row => levelOf(row) === filter), [data, filter])
  const latest = data[0]
  const windowUtc = latest && new Date(latest.windowStart).toISOString()
  const tally = useMemo(() => ({
    high: data.filter(row => row.rule?.severity === 'HIGH').length,
    medium: data.filter(row => row.rule?.severity === 'MEDIUM').length,
    sources: new Set(data.map(row => row.sourceIp).filter(Boolean)).size,
  }), [data])
  const selectedAlert = data.find(alert => alert.id === selected)
  const sort = sorting[0]
  const table = useReactTable({
    data: visible, columns, getRowId: (row) => row.id, state: { sorting },
    getCoreRowModel: getCoreRowModel(), getSortedRowModel: getSortedRowModel(),
  })

  return (
    <>
      <main className="page">
        <PageHeader
          title={user ? `你好，${user.username}` : '告警中心'}
          description={alerts.isSuccess && data.length > 0
            ? `共 ${data.length} 条告警，涉及 ${tally.sources} 个源 IP。${rules.isSuccess ? `其中 ${tally.high} 条高危，${tally.medium} 条中危。` : ''}`
            : '导入合成日志，查看规则命中和告警证据。'}
          actions={<>
            <Button variant="outline" onPress={() => { void alerts.refetch(); if (rules.isError) void rules.refetch() }} isDisabled={alerts.isFetching}>
              <RefreshCw size={16} aria-hidden />刷新
            </Button>
            <Button onPress={() => setImporting(true)}><Plus size={16} aria-hidden />导入日志</Button>
          </>}
        />

        {alerts.isSuccess && (
          <section className="panel" aria-label={latest ? '最新告警' : '示例导入'}>
            {latest ? (
              <div className="spotlight">
                <div className="latest-time">
                  <strong>{windowUtc.slice(11, 16)}</strong>
                  <small>{windowUtc.slice(5, 10)} UTC</small>
                </div>
                <div className="highlight">
                  <div className="row">
                    <h2>{latest.rule?.name ?? latest.ruleCode}</h2>
                    <span className="severity" data-level={levelOf(latest)}>{severityLabels[levelOf(latest)]}</span>
                  </div>
                  <p>最新告警 · {latest.sourceIp ?? latest.sourceKey} · 命中 {latest.hitCount} 次</p>
                </div>
                <div className="row">
                  <Button variant="outline" onPress={() => setSelected(latest.id)}>查看证据</Button>
                  <Link className="action-link" to="/analysis" search={{ alert: latest.id }}><Sparkles size={16} aria-hidden />AI 分析</Link>
                </div>
              </div>
            ) : <SampleImport />}
          </section>
        )}

        <section className="panel" aria-label="告警列表">
          <div className="panel-head">
            <h2>告警列表 {alerts.isSuccess && <span className="count">{visible.length}</span>}</h2>
            {rules.isSuccess && data.length > 0 && (
              <div className="segments" role="group" aria-label="按严重度筛选">
                {(['ALL', 'HIGH', 'MEDIUM'] as const).map(level => (
                  <button key={level} aria-pressed={filter === level} onClick={() => setFilter(level)}>
                    {level === 'ALL' ? '全部' : severityLabels[level]}
                  </button>
                ))}
              </div>
            )}
          </div>
          {rules.isError && <div className="panel-body"><Notice tone="error">规则名称和严重度加载失败，请刷新后重试。</Notice></div>}
          {alerts.isPending && <Loading label="正在加载告警" />}
          {alerts.isError && <QueryFailure error={alerts.error} retry={alerts.refetch} />}
          {alerts.isSuccess && !data.length && <Empty icon={<FileSearch size={24} aria-hidden />} title="还没有告警"
            hint="导入示例或自己的合成日志后，命中规则的事件会显示在这里。" />}
          {alerts.isSuccess && data.length > 0 && (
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
                    <Empty icon={<FileSearch size={26} aria-hidden />} title="没有符合条件的告警" hint="切换到「全部」查看其他告警。" />
                  )}>
                    {table.getRowModel().rows.map((row) => (
                      <Table.Row key={row.id} id={row.id} data-severity={levelOf(row.original)}>
                        {row.getVisibleCells().map((cell) => (
                          <Table.Cell key={cell.id} className={compactHiddenColumns.has(cell.column.id) ? 'compact-hidden' : undefined}>
                            {cell.column.id === 'details'
                              ? <Button variant="outline" size="sm" onPress={() => setSelected(row.original.id)}
                                  aria-label={`调查告警 ${row.original.rule?.name ?? row.original.ruleCode} ${row.original.sourceIp ?? '全部 IP'}`}>调查</Button>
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
        {rules.isSuccess && (
          <section className="panel" aria-labelledby="rules-title">
            <div className="panel-head">
              <h2 id="rules-title">检测规则 <span className="count">{rules.data.length}</span></h2>
              <span className="muted">按来源和源 IP 统计</span>
            </div>
            <ul className="rule-list">
              {rules.data.map(rule => {
                const Icon = rule.code.startsWith('RULE-SSH') ? Terminal : rule.code === 'RULE-HTTP-001' ? Activity : Globe
                return (
                  <li key={rule.code}>
                    <span className="tile" data-rule={rule.code}><Icon size={16} aria-hidden /></span>
                    <strong>{rule.name}</strong>
                    <span className="rule-code">{rule.code}</span>
                    <span className="muted">{rule.windowMinutes} 分钟内 ≥ {rule.threshold} 次</span>
                    <span className="severity" data-level={rule.severity}>{severityLabels[rule.severity]}</span>
                  </li>
                )
              })}
            </ul>
          </section>
        )}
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
              <Drawer.Body><ImportPanel /></Drawer.Body>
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
        <span className="severity" data-level={level}>{severityLabels[level]}</span>
        <h2>{alert.rule?.name ?? current.ruleCode}</h2>
        <span className="rule-code">{current.ruleCode}</span>
      </div>
      <dl className="facts">
        <div><dt>源 IP</dt><dd><code>{current.sourceIp ?? '全部 IP'}</code></dd></div>
        <div><dt>来源</dt><dd><code>{current.sourceKey}</code></dd></div>
        <div><dt>命中次数</dt><dd>{current.hitCount}{!current.signal && alert.rule && ` 次（阈值 ${alert.rule.threshold}）`}</dd></div>
        <div><dt>检测窗口</dt><dd>{alert.rule ? `${alert.rule.windowMinutes} 分钟` : '—'}</dd></div>
        {current.signal && <>
          <div><dt>Z-Score / 阈值</dt><dd>{current.signal.score.toFixed(3)} / {current.signal.threshold}</dd></div>
          <div><dt>历史窗口</dt><dd>{current.signal.samples} 个</dd></div>
          <div><dt>历史均值</dt><dd>{current.signal.mean.toFixed(3)}</dd></div>
          <div><dt>样本标准差</dt><dd>{current.signal.deviation.toFixed(3)}</dd></div>
          <div className="wide"><dt>统计依据</dt><dd>{current.signal.algorithm} · {current.signal.policyVersion} · 修订 {current.signal.revision}</dd></div>
        </>}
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
