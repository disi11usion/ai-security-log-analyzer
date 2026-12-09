import { Button, Spinner, Table } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { flexRender, getCoreRowModel, useReactTable, type ColumnDef } from '@tanstack/react-table'
import { useState, type FormEvent } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { currentUserQuery } from '../auth/auth-api'
import {
  createDocument, deleteDocument, getDocument, knowledgeKey, listChunks, listDocuments, listVersions,
  statusLabels, uploadVersion, visibilityLabels, withdrawDocument,
  type KnowledgeDocument, type KnowledgeVersion, type UploadResult,
} from './knowledge-api'
import { IndexVersion, KnowledgeSearch } from './KnowledgeSearch'
import './knowledge.css'

const noDocuments: KnowledgeDocument[] = []
const documentColumns: ColumnDef<KnowledgeDocument>[] = [
  { accessorKey: 'title', header: '文档' },
  { accessorKey: 'status', header: '状态', cell: ({ row }) => statusLabels[row.original.status] },
  { accessorKey: 'visibility', header: '可见性', cell: ({ row }) => visibilityLabels[row.original.visibility] },
  { id: 'open', header: '操作' },
]

export function KnowledgeWorkspace() {
  const user = useQuery(currentUserQuery)
  const admin = user.data?.roles.includes('ADMIN') ?? false
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string>()
  const documents = useQuery({
    queryKey: [...knowledgeKey, 'list', page],
    queryFn: ({ signal }) => listDocuments(page, signal),
  })
  const table = useReactTable({
    data: documents.data?.items ?? noDocuments, columns: documentColumns, getCoreRowModel: getCoreRowModel(),
    getRowId: row => row.id,
  })

  return (
    <main className="shell workspace knowledge">
      <section className="intro">
        <h1>安全知识库</h1>
        <p>管理安全知识文档，查看历史版本和带原文定位的分块。</p>
      </section>
      <KnowledgeSearch />
      {admin && (
        <details className="text-import">
          <summary>导入知识文档</summary>
          <UploadForm create submitUpload={createDocument} onUploaded={async result => {
            setPage(0)
            setSelected(result.documentId)
            await client.invalidateQueries({ queryKey: knowledgeKey })
          }} />
        </details>
      )}
      <section className="alerts-panel" aria-labelledby="knowledge-list">
        <div className="panel-heading"><h2 id="knowledge-list">知识文档</h2></div>
        {documents.isPending && <Loading label="正在读取文档" />}
        {documents.isError && <QueryFailure error={documents.error} retry={documents.refetch} />}
        {documents.isSuccess && (
          <>
            <Table variant="secondary" className="alert-table">
              <Table.ScrollContainer>
                <Table.Content aria-label="知识文档列表">
                  <Table.Header>
                    {table.getFlatHeaders().map(header => (
                      <Table.Column key={header.id} id={header.id} isRowHeader={header.id === 'title'}>
                        {flexRender(header.column.columnDef.header, header.getContext())}
                      </Table.Column>
                    ))}
                  </Table.Header>
                  <Table.Body renderEmptyState={() => <p className="table-state">暂无可见文档。</p>}>
                    {table.getRowModel().rows.map(row => (
                      <Table.Row key={row.id} id={row.id}>
                        {row.getVisibleCells().map(cell => (
                          <Table.Cell key={cell.id}>
                            {cell.column.id === 'open'
                              ? <Button variant="ghost" size="sm" aria-label={`查看 ${row.original.title}`}
                                  onPress={() => setSelected(row.id)}>查看</Button>
                              : flexRender(cell.column.columnDef.cell, cell.getContext())}
                          </Table.Cell>
                        ))}
                      </Table.Row>
                    ))}
                  </Table.Body>
                </Table.Content>
              </Table.ScrollContainer>
            </Table>
            <Pager page={page} hasNext={documents.data.hasNext} change={setPage} label="文档" />
          </>
        )}
      </section>
      {selected && <DocumentPanel key={selected} id={selected} admin={admin} close={() => setSelected(undefined)} />}
    </main>
  )
}

function DocumentPanel({ id, admin, close }: { id: string; admin: boolean; close: () => void }) {
  const client = useQueryClient()
  const base = [...knowledgeKey, id]
  const [versionPage, setVersionPage] = useState(0)
  const [selectedVersion, setSelectedVersion] = useState<KnowledgeVersion>()
  const document = useQuery({ queryKey: [...base, 'detail'], queryFn: ({ signal }) => getDocument(id, signal) })
  const versions = useQuery({
    queryKey: [...base, 'versions', versionPage], queryFn: ({ signal }) => listVersions(id, versionPage, signal),
    enabled: document.isSuccess,
  })
  const lifecycle = useMutation({
    mutationFn: (action: 'withdraw' | 'delete') => action === 'withdraw' ? withdrawDocument(id) : deleteDocument(id),
    onSuccess: () => client.invalidateQueries({ queryKey: knowledgeKey }),
  })

  const current = document.data
  return (
    <section className="alerts-panel knowledge-detail" aria-labelledby="document-detail">
      <div className="panel-heading">
        <h2 id="document-detail">{current?.title ?? '文档详情'}</h2>
        <Button variant="outline" size="sm" onPress={close}>关闭详情</Button>
      </div>
      {document.isPending && <Loading label="正在读取文档详情" />}
      {document.isError && <QueryFailure error={document.error} retry={document.refetch} />}
      {document.isSuccess && current && (
        <div className="knowledge-detail-body">
          <dl className="evidence-summary">
            <div><dt>来源</dt><dd>{current.source}</dd></div>
            <div><dt>许可</dt><dd>{current.license}</dd></div>
            <div><dt>状态</dt><dd>{statusLabels[current.status]}</dd></div>
            <div><dt>可见性</dt><dd>{visibilityLabels[current.visibility]}</dd></div>
            <div><dt>更新于（UTC）</dt><dd>{formatTime(current.updatedAt)}</dd></div>
          </dl>
          {admin && current.status !== 'DELETED' && (
            <div className="flex flex-wrap gap-2">
              {current.status === 'CHUNKED' && (
                <Button variant="outline" isDisabled={lifecycle.isPending}
                  onPress={() => { if (window.confirm('撤回后分析员将无法查看此文档。')) lifecycle.mutate('withdraw') }}>撤回文档</Button>
              )}
              <Button variant="outline" isDisabled={lifecycle.isPending}
                onPress={() => { if (window.confirm('标记为已删除并保留历史记录？')) lifecycle.mutate('delete') }}>逻辑删除</Button>
            </div>
          )}
          {lifecycle.isError && <p role="alert" className="notice error">{lifecycle.error.message}</p>}
          {lifecycle.isSuccess && <p role="status" className="notice success">文档状态已更新。</p>}
          {admin && current.status === 'CHUNKED' && (
            <details className="text-import">
              <summary>上传新版本</summary>
              <UploadForm submitUpload={form => uploadVersion(id, form)} onUploaded={async result => {
                setVersionPage(0)
                setSelectedVersion(result.version)
                await client.invalidateQueries({ queryKey: knowledgeKey })
              }} />
            </details>
          )}
          <h3>历史版本</h3>
          {versions.isPending && <Loading label="正在读取历史版本" />}
          {versions.isError && <QueryFailure error={versions.error} retry={versions.refetch} />}
          {versions.isSuccess && (
            <>
              {versions.data.items.length === 0 && <p className="muted">本页无版本。</p>}
              <ul className="knowledge-versions">
                {versions.data.items.map(version => (
                  <li key={version.id}>
                    <strong>版本 {version.versionNumber}</strong>
                    <span>{version.contentType === 'MARKDOWN' ? 'Markdown' : 'TXT'} · {version.chunkCount} 块 · {version.characterCount} 字符</span>
                    <Button variant={selectedVersion?.id === version.id ? 'secondary' : 'outline'} size="sm"
                      onPress={() => setSelectedVersion(version)}>预览分块</Button>
                    {admin && current.status === 'CHUNKED' && versionPage === 0 &&
                      version.id === versions.data.items[0]?.id && <IndexVersion documentId={id} versionId={version.id} />}
                  </li>
                ))}
              </ul>
              <Pager page={versionPage} hasNext={versions.data.hasNext} change={setVersionPage} label="版本" />
            </>
          )}
          {selectedVersion && <ChunkPreview key={selectedVersion.id} id={id} version={selectedVersion} />}
        </div>
      )}
    </section>
  )
}

function ChunkPreview({ id, version }: { id: string; version: KnowledgeVersion }) {
  const [page, setPage] = useState(0)
  const chunks = useQuery({
    queryKey: [...knowledgeKey, id, 'chunks', version.id, page],
    queryFn: ({ signal }) => listChunks(id, version.id, page, signal),
  })
  return (
    <section aria-label="分块预览">
      <h3>版本 {version.versionNumber} 分块 · 共 {version.chunkCount} 块</h3>
      {chunks.isPending && <Loading label="正在读取分块" />}
      {chunks.isError && <QueryFailure error={chunks.error} retry={chunks.refetch} />}
      {chunks.isSuccess && (
        <>
          {chunks.data.items.length === 0 && <p className="muted">本页无分块。</p>}
          <ol className="knowledge-chunks">
            {chunks.data.items.map(chunk => (
              <li key={chunk.id}>
                <h4>第 {chunk.chunkIndex + 1} 块{chunk.headingPath.length > 0 && ` · ${chunk.headingPath.join(' / ')}`}</h4>
                <p className="muted">原文 [{chunk.sourceStart}, {chunk.sourceEnd}) · {chunk.characterCount} 个码点</p>
                <pre>{chunk.content}</pre>
              </li>
            ))}
          </ol>
          <Pager page={page} hasNext={chunks.data.hasNext} change={setPage} label="分块" />
        </>
      )}
    </section>
  )
}

function UploadForm({ create = false, submitUpload, onUploaded }: {
  create?: boolean
  submitUpload: (form: FormData) => Promise<UploadResult>
  onUploaded: (result: UploadResult) => Promise<void>
}) {
  const [validation, setValidation] = useState('')
  const upload = useMutation({ mutationFn: submitUpload, onSuccess: onUploaded })
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const file = data.get('file')
    if (!(file instanceof File) || file.size === 0 || file.size > 256 * 1024) {
      setValidation('请选择非空文件，大小最多 256 KiB。')
      return
    }
    setValidation('')
    upload.mutate(data)
  }
  return (
    <form className="text-import-form" onSubmit={submit}>
      {create && (
        <div className="knowledge-form-fields">
          <label>标题<input name="title" required maxLength={256} /></label>
          <label>来源<input name="source" required maxLength={1000} /></label>
          <label>许可<input name="license" required maxLength={1000} /></label>
          <label>可见性<select aria-label="可见性" name="visibility" defaultValue="RESTRICTED">
            <option value="RESTRICTED">仅管理员</option><option value="SHARED">共享</option>
          </select></label>
        </div>
      )}
      <label>{create ? '知识文档文件' : '版本文件'}<input name="file" type="file" accept=".md,.txt" required /></label>
      <Button type="submit" isPending={upload.isPending}>{create ? '导入并分块' : '上传并分块'}</Button>
      {validation && <p role="alert" className="notice error">{validation}</p>}
      {upload.isError && <p role="alert" className="notice error">{upload.error.message}</p>}
      {upload.isSuccess && !validation && (
        <p role="status" className="notice success">
          {upload.data.duplicate ? '内容重复，已返回原版本。' : '已保存并分块。'} 版本 {upload.data.version.versionNumber} · {upload.data.version.chunkCount} 块 · {upload.data.version.characterCount} 字符
        </p>
      )}
    </form>
  )
}

function Loading({ label }: { label: string }) {
  return <p className="table-state" role="status"><Spinner size="sm" />{label}</p>
}

function QueryFailure({ error, retry }: { error: Error; retry: () => void }) {
  return <div className="table-state"><p role="alert">{error.message}</p><Button variant="outline" onPress={retry}>重试</Button></div>
}

function Pager({ page, hasNext, change, label }: {
  page: number; hasNext: boolean; change: (page: number) => void; label: string
}) {
  if (page === 0 && !hasNext) return null
  return (
    <div className="log-pager">
      <span aria-live="polite">{label}第 {page + 1} 页</span>
      <div className="flex gap-2">
        <Button variant="outline" isDisabled={page === 0} onPress={() => change(page - 1)}>上一页{label}</Button>
        <Button variant="outline" isDisabled={!hasNext} onPress={() => change(page + 1)}>下一页{label}</Button>
      </div>
    </div>
  )
}
