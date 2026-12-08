import { Button, Drawer, Spinner, Table } from '@heroui/react'
import { useQuery } from '@tanstack/react-query'
import { type ColumnDef, flexRender, getCoreRowModel, useReactTable } from '@tanstack/react-table'
import { ArrowUpRight, ChevronLeft, ChevronRight, FileSearch, Search } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { eventTypes, getLog, listLogs, listLogSources, logExplorerKey, type LogEntry, type LogFilters } from './log-api'

const noFilters: LogFilters = { sourceKey: '', sourceIp: '', eventType: '', httpMethod: '', httpStatus: '', requestPath: '', from: '', to: '' }
const noEntries: LogEntry[] = []
const compactColumns = new Set(['sourceKey', 'sourceIp', 'http'])

const columns: ColumnDef<LogEntry>[] = [
  { accessorKey: 'eventTime', header: '事件时间（UTC）',
    cell: ({ row }) => <time dateTime={row.original.eventTime}>{formatTime(row.original.eventTime)}</time> },
  { accessorKey: 'eventType', header: '事件类型',
    cell: ({ row }) => <span className="rule-code">{eventTypes[row.original.eventType]}</span> },
  { accessorKey: 'sourceKey', header: '来源', cell: ({ row }) => <code>{row.original.sourceKey}</code> },
  { accessorKey: 'sourceIp', header: '源 IP', cell: ({ row }) => <code>{row.original.sourceIp}</code> },
  { id: 'http', header: 'HTTP 请求',
    cell: ({ row: { original: log } }) => log.httpMethod
      ? <code>{log.httpMethod} {log.requestPath} · {log.httpStatus}</code> : '—' },
  { id: 'details', header: '操作' },
]

export function LogExplorer() {
  const [draft, setDraft] = useState(noFilters)
  const [filters, setFilters] = useState(noFilters)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(50)
  const [selected, setSelected] = useState<string | null>(null)
  const [validationError, setValidationError] = useState('')
  const entries = useQuery({
    queryKey: [...logExplorerKey, 'list', filters, page, size],
    queryFn: ({ signal }) => listLogs(filters, page, size, signal),
  })
  const sources = useQuery({
    queryKey: [...logExplorerKey, 'sources'],
    queryFn: ({ signal }) => listLogSources(signal),
  })
  const table = useReactTable({
    data: entries.data?.items ?? noEntries,
    columns,
    getRowId: (row) => row.id,
    getCoreRowModel: getCoreRowModel(),
    manualPagination: true,
  })

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (draft.from && draft.to && new Date(`${draft.from}Z`) >= new Date(`${draft.to}Z`)) {
      setValidationError('开始时间必须早于结束时间。')
      return
    }
    setValidationError('')
    setFilters({ ...draft, sourceIp: draft.sourceIp.trim(), requestPath: draft.requestPath.trim() })
    setPage(0)
  }

  function resetFilters() {
    setDraft(noFilters)
    setFilters(noFilters)
    setValidationError('')
    setPage(0)
  }

  return (
    <>
      <main className="shell workspace">
        <section className="intro">
          <h1>日志查询</h1>
          <p>按来源、IP、事件类型、HTTP 字段和时间范围查询本地合成事件。</p>
        </section>

        <form className="log-filters" onSubmit={applyFilters}>
          <div className="log-filter-fields">
            <label>来源
              <select aria-label="来源" value={draft.sourceKey} disabled={!sources.isSuccess}
                onChange={(event) => setDraft({ ...draft, sourceKey: event.target.value })}>
                <option value="">{sources.isPending ? '正在加载来源' : '全部来源'}</option>
                {sources.data?.map((source) => <option key={source.id} value={source.sourceKey}>{source.sourceKey}</option>)}
              </select>
            </label>
            <label>源 IP
              <input value={draft.sourceIp} maxLength={45} placeholder="例如 192.0.2.44"
                onChange={(event) => setDraft({ ...draft, sourceIp: event.target.value })} />
            </label>
            <label>事件类型
              <select aria-label="事件类型" value={draft.eventType} onChange={(event) => setDraft({ ...draft, eventType: event.target.value })}>
                <option value="">全部事件</option>
                {Object.entries(eventTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </label>
            <label>HTTP 方法
              <input value={draft.httpMethod} maxLength={32} pattern="[A-Z][A-Z0-9_\-]{0,31}" placeholder="例如 GET"
                onChange={event => setDraft({ ...draft, httpMethod: event.target.value.toUpperCase() })} />
            </label>
            <label>HTTP 状态码
              <input value={draft.httpStatus} type="number" min={100} max={599} placeholder="例如 404"
                onChange={event => setDraft({ ...draft, httpStatus: event.target.value })} />
            </label>
            <label>脱敏路径
              <input value={draft.requestPath} maxLength={256} placeholder="例如 /api/v1/users/:redacted"
                onChange={event => setDraft({ ...draft, requestPath: event.target.value })} />
            </label>
            <label>开始时间（UTC）
              <input type="datetime-local" value={draft.from} onChange={(event) => setDraft({ ...draft, from: event.target.value })} />
            </label>
            <label>结束时间（UTC）
              <input type="datetime-local" value={draft.to} onChange={(event) => setDraft({ ...draft, to: event.target.value })} />
            </label>
          </div>
          {sources.isError && (
            <div className="flex flex-wrap items-center gap-2">
              <p className="notice error" role="alert">来源加载失败。{sources.error.message}</p>
              <Button size="sm" type="button" variant="outline" onPress={() => void sources.refetch()}>重试来源</Button>
            </div>
          )}
          {validationError && <p className="notice error" role="alert">{validationError}</p>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit"><Search size={16} aria-hidden />应用筛选</Button>
            <Button type="button" variant="outline" onPress={resetFilters}>清除筛选</Button>
          </div>
        </form>

        <section className="alerts-panel" aria-labelledby="log-list-title">
          <div className="panel-heading">
            <div><h2 id="log-list-title">事件记录</h2><p>按事件时间倒序</p></div>
            <label className="log-page-size">每页条数
              <select aria-label="每页条数" value={size} onChange={(event) => { setSize(Number(event.target.value)); setPage(0) }}>
                {[50, 100, 200].map((value) => <option key={value}>{value}</option>)}
              </select>
            </label>
          </div>
          {entries.isPending && <p className="table-state" role="status"><Spinner size="sm" />正在加载日志</p>}
          {entries.isError && (
            <div className="table-state error">
              <p role="alert">{entries.error.message}</p>
              <Button variant="outline" onPress={() => void entries.refetch()}>重试</Button>
            </div>
          )}
          {entries.isSuccess && (
            <Table variant="secondary" className="alert-table log-table">
              <Table.ScrollContainer>
                <Table.Content aria-label="日志列表">
                  <Table.Header>
                    {table.getFlatHeaders().map((header) => (
                      <Table.Column key={header.id} id={header.id} isRowHeader={header.id === 'eventTime'}
                        className={compactColumns.has(header.id) ? 'compact-hidden' : undefined}>
                        {flexRender(header.column.columnDef.header, header.getContext())}
                      </Table.Column>
                    ))}
                  </Table.Header>
                  <Table.Body renderEmptyState={() => (
                    <div className="empty"><FileSearch size={26} aria-hidden /><p>没有匹配的日志</p><span>调整筛选条件，或在告警工作台导入样本。</span></div>
                  )}>
                    {table.getRowModel().rows.map((row) => (
                      <Table.Row key={row.id} id={row.id}>
                        {row.getVisibleCells().map((cell) => (
                          <Table.Cell key={cell.id} className={compactColumns.has(cell.column.id) ? 'compact-hidden' : undefined}>
                            {cell.column.id === 'details'
                              ? <Button variant="ghost" size="sm" onPress={() => setSelected(row.id)}>详情<ArrowUpRight size={15} aria-hidden /></Button>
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
          <footer className="log-pager">
            <p aria-live="polite">第 {page + 1} 页{entries.data ? ` · 本页 ${entries.data.items.length} 条` : ''}</p>
            <div className="flex gap-2">
              <Button variant="outline" isDisabled={page === 0} onPress={() => setPage(page - 1)}><ChevronLeft size={16} aria-hidden />上一页</Button>
              <Button variant="outline" isDisabled={!entries.data?.hasNext || entries.isFetching} onPress={() => setPage(page + 1)}>下一页<ChevronRight size={16} aria-hidden /></Button>
            </div>
          </footer>
        </section>
      </main>

      <Drawer>
        <Drawer.Backdrop isOpen={selected !== null} onOpenChange={(open) => { if (!open) setSelected(null) }}>
          <Drawer.Content placement="right">
            <Drawer.Dialog className="evidence-dialog">
              <Drawer.CloseTrigger aria-label="关闭日志详情" />
              <Drawer.Header><Drawer.Heading>日志详情</Drawer.Heading></Drawer.Header>
              <Drawer.Body>{selected && <LogDetails id={selected} />}</Drawer.Body>
            </Drawer.Dialog>
          </Drawer.Content>
        </Drawer.Backdrop>
      </Drawer>
    </>
  )
}

function LogDetails({ id }: { id: string }) {
  const detail = useQuery({
    queryKey: [...logExplorerKey, 'detail', id],
    queryFn: ({ signal }) => getLog(id, signal),
  })
  if (detail.isPending) return <p className="table-state" role="status"><Spinner size="sm" />正在加载日志详情</p>
  if (detail.isError) {
    return (
      <div><p role="alert" className="notice error">{detail.error.message}</p><Button variant="outline" onPress={() => void detail.refetch()}>重试详情</Button></div>
    )
  }
  const log = detail.data
  return (
    <dl className="evidence-summary">
      <div><dt>事件类型</dt><dd>{eventTypes[log.eventType]}</dd></div>
      <div><dt>来源</dt><dd>{log.sourceKey}</dd></div>
      <div><dt>源 IP</dt><dd>{log.sourceIp}</dd></div>
      {log.httpMethod && (
        <>
          <div><dt>HTTP 方法</dt><dd>{log.httpMethod}</dd></div>
          <div><dt>HTTP 状态码</dt><dd>{log.httpStatus}</dd></div>
          <div className="col-span-2"><dt>脱敏路径</dt><dd>{log.requestPath}</dd></div>
        </>
      )}
      <div><dt>外部事件 ID</dt><dd>{log.externalEventId ?? '无'}</dd></div>
      <div><dt>事件时间（UTC）</dt><dd>{formatTime(log.eventTime)}</dd></div>
      <div><dt>接收时间（UTC）</dt><dd>{formatTime(log.ingestedAt)}</dd></div>
      <div className="col-span-2"><dt>日志 ID</dt><dd>{log.id}</dd></div>
    </dl>
  )
}
