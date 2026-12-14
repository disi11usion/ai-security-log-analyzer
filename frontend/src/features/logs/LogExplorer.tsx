import { Button, Drawer, Table } from '@heroui/react'
import { useQuery } from '@tanstack/react-query'
import { type ColumnDef, flexRender, getCoreRowModel, useReactTable } from '@tanstack/react-table'
import { ChevronLeft, ChevronRight, FileSearch, Search, SlidersHorizontal } from 'lucide-react'
import { type FormEvent, useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { Empty, Loading, Notice, PageHeader, QueryFailure } from '../../shared/ui/page'
import { eventTypes, getLog, listLogs, listLogSources, logExplorerKey, type LogEntry, type LogFilters } from './log-api'

const noFilters: LogFilters = { sourceKey: '', sourceIp: '', eventType: '', httpMethod: '', httpStatus: '', requestPath: '', from: '', to: '' }
const noEntries: LogEntry[] = []
const compactColumns = new Set(['sourceKey', 'sourceIp', 'http'])

const detection = { PENDING: '待检测', COUNTED: '已计入', TOO_LATE: '迟到未计入', FUTURE_EVENT_TIME: '未来时间未计入' }
const typeTones: Record<LogEntry['eventType'], string | undefined> = { AUTH_FAILURE: 'danger', AUTH_SUCCESS: 'ok', HTTP_REQUEST: undefined }

const columns: ColumnDef<LogEntry>[] = [
  { accessorKey: 'eventTime', header: '事件时间（UTC）',
    cell: ({ row }) => <time dateTime={row.original.eventTime}>{formatTime(row.original.eventTime)}</time> },
  { accessorKey: 'detectionStatus', header: '检测状态', cell: ({ row }) => detection[row.original.detectionStatus] },
  { accessorKey: 'eventType', header: '类型',
    cell: ({ row }) => <span className="tag" data-tone={typeTones[row.original.eventType]}>{eventTypes[row.original.eventType]}</span> },
  { accessorKey: 'sourceIp', header: '源 IP', cell: ({ row }) => <code>{row.original.sourceIp}</code> },
  { accessorKey: 'sourceKey', header: '来源', cell: ({ row }) => <code>{row.original.sourceKey}</code> },
  { id: 'http', header: 'HTTP 请求',
    cell: ({ row: { original: log } }) => log.httpMethod
      ? <code>{log.httpMethod} {log.requestPath} <span className="http-status" data-class={String(log.httpStatus ?? '').charAt(0)}>{log.httpStatus}</span></code>
      : <span className="muted">—</span> },
  { id: 'details', header: '' },
]

export function LogExplorer() {
  const [advanced, setAdvanced] = useState(false)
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
      setAdvanced(true)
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

  const extraCount = [draft.httpMethod, draft.httpStatus, draft.requestPath, draft.from, draft.to].filter(Boolean).length

  return (
    <>
      <main className="page">
        <PageHeader title="日志查询" description="按时间倒序查看已入库的事件。HTTP 路径已脱敏，时间均为 UTC。" />

        <form className="panel" onSubmit={applyFilters} aria-label="筛选条件">
          <div className="panel-head">
            <h2><SlidersHorizontal size={16} aria-hidden />筛选条件</h2>
            <button className="text-action" type="button" onClick={resetFilters}>清除筛选</button>
          </div>
          <div className="panel-body form">
            <div className="fields fields-4">
              <label className="field">来源
                <select value={draft.sourceKey} disabled={!sources.isSuccess}
                  onChange={(event) => setDraft({ ...draft, sourceKey: event.target.value })}>
                  <option value="">{sources.isPending ? '正在加载来源' : '全部来源'}</option>
                  {sources.data?.map((source) => <option key={source.id} value={source.sourceKey}>{source.sourceKey}</option>)}
                </select>
              </label>
              <label className="field">源 IP
                <input value={draft.sourceIp} maxLength={45} placeholder="192.0.2.44"
                  onChange={(event) => setDraft({ ...draft, sourceIp: event.target.value })} />
              </label>
              <label className="field">事件类型
                <select value={draft.eventType} onChange={(event) => setDraft({ ...draft, eventType: event.target.value })}>
                  <option value="">全部类型</option>
                  {Object.entries(eventTypes).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                </select>
              </label>
              <button className="text-action filter-toggle" type="button" aria-controls="extra-filters"
                aria-expanded={advanced} onClick={() => setAdvanced(!advanced)}>
                {advanced ? '收起' : '展开'} HTTP 和时间条件{extraCount > 0 && `（${extraCount}）`}
              </button>
              <div id="extra-filters" data-expanded={advanced} onInvalid={() => setAdvanced(true)}>
                <label className="field">HTTP 方法
                  <input value={draft.httpMethod} maxLength={32} pattern="[A-Z][A-Z0-9_\-]{0,31}" placeholder="GET"
                    onChange={event => setDraft({ ...draft, httpMethod: event.target.value.toUpperCase() })} />
                </label>
                <label className="field">HTTP 状态码
                  <input value={draft.httpStatus} type="number" min={100} max={599} placeholder="404"
                    onChange={event => setDraft({ ...draft, httpStatus: event.target.value })} />
                </label>
                <label className="field">脱敏路径
                  <input value={draft.requestPath} maxLength={256} placeholder="/api/v1/users/:redacted"
                    onChange={event => setDraft({ ...draft, requestPath: event.target.value })} />
                </label>
                <label className="field">开始时间（UTC）
                  <input type="datetime-local" value={draft.from} onChange={(event) => setDraft({ ...draft, from: event.target.value })} />
                </label>
                <label className="field">结束时间（UTC）
                  <input type="datetime-local" value={draft.to} onChange={(event) => setDraft({ ...draft, to: event.target.value })} />
                </label>
              </div>
            </div>
            {sources.isError && (
              <div className="row">
                <Notice tone="error">来源加载失败。{sources.error.message}</Notice>
                <Button size="sm" type="button" variant="outline" onPress={() => void sources.refetch()}>重试来源</Button>
              </div>
            )}
            {validationError && <Notice tone="error">{validationError}</Notice>}
            <div className="row">
              <Button type="submit"><Search size={16} aria-hidden />查询</Button>
            </div>
          </div>
        </form>

        <section className="panel" aria-labelledby="log-list-title">
          <div className="panel-head">
            <h2 id="log-list-title">事件记录</h2>
            <label className="field" style={{ gridAutoFlow: 'column', alignItems: 'center' }}>每页
              <select value={size} onChange={(event) => { setSize(Number(event.target.value)); setPage(0) }}>
                {[50, 100, 200].map((value) => <option key={value}>{value}</option>)}
              </select>
            </label>
          </div>
          {entries.isPending && <Loading label="正在加载日志" />}
          {entries.isError && <QueryFailure error={entries.error} retry={entries.refetch} />}
          {entries.isSuccess && (
            <Table variant="secondary" className="data-table">
              <Table.ScrollContainer>
                <Table.Content aria-label="日志列表">
                  <Table.Header>
                    {table.getFlatHeaders().map((header) => (
                      <Table.Column key={header.id} id={header.id} isRowHeader={header.id === 'eventTime'}
                        className={compactColumns.has(header.id) ? 'compact-hidden' : undefined}>
                        {header.id === 'details' ? <span className="sr-only">操作</span> : flexRender(header.column.columnDef.header, header.getContext())}
                      </Table.Column>
                    ))}
                  </Table.Header>
                  <Table.Body renderEmptyState={() => (
                    <Empty icon={<FileSearch size={26} aria-hidden />} title="没有匹配的日志" hint="放宽筛选条件，或先在告警页导入日志。" />
                  )}>
                    {table.getRowModel().rows.map((row) => (
                      <Table.Row key={row.id} id={row.id}>
                        {row.getVisibleCells().map((cell) => (
                          <Table.Cell key={cell.id} className={compactColumns.has(cell.column.id) ? 'compact-hidden' : undefined}>
                            {cell.column.id === 'details'
                              ? <Button variant="ghost" size="sm" onPress={() => setSelected(row.id)}>详情</Button>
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
          <footer className="panel-foot">
            <p aria-live="polite">第 {page + 1} 页{entries.data ? ` · 本页 ${entries.data.items.length} 条` : ''}</p>
            <div className="row">
              <Button size="sm" variant="outline" isDisabled={page === 0} onPress={() => setPage(page - 1)}><ChevronLeft size={16} aria-hidden />上一页</Button>
              <Button size="sm" variant="outline" isDisabled={!entries.data?.hasNext || entries.isFetching} onPress={() => setPage(page + 1)}>下一页<ChevronRight size={16} aria-hidden /></Button>
            </div>
          </footer>
        </section>
      </main>

      <Drawer>
        <Drawer.Backdrop isOpen={selected !== null} onOpenChange={(open) => { if (!open) setSelected(null) }}>
          <Drawer.Content placement="right">
            <Drawer.Dialog className="side-dialog">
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
  if (detail.isPending) return <Loading label="正在加载日志详情" />
  if (detail.isError) return <QueryFailure error={detail.error} retry={detail.refetch} retryLabel="重试详情" />
  const log = detail.data
  return (
    <>
      <div className="dossier-head">
        <span className="tag" data-tone={typeTones[log.eventType]} style={{ justifySelf: 'start' }}>{eventTypes[log.eventType]}</span>
        <h2>{formatTime(log.eventTime)} UTC</h2>
      </div>
      {log.httpMethod && <code className="tape">{log.httpMethod} {log.requestPath}  {log.httpStatus}</code>}
      <dl className="facts">
        <div><dt>源 IP</dt><dd><code>{log.sourceIp}</code></dd></div>
        <div><dt>来源</dt><dd><code>{log.sourceKey}</code></dd></div>
        <div><dt>外部事件 ID</dt><dd>{log.externalEventId ?? '无'}</dd></div>
        <div><dt>检测状态</dt><dd>{detection[log.detectionStatus]}</dd></div>
        <div><dt>接收时间（UTC）</dt><dd>{formatTime(log.ingestedAt)}</dd></div>
        <div className="wide"><dt>日志 ID</dt><dd><code>{log.id}</code></dd></div>
      </dl>
    </>
  )
}
