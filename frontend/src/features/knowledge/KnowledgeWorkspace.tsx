import { Button, Drawer, Table } from '@heroui/react'
import { BookOpen, FileText, Plus } from 'lucide-react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { flexRender, getCoreRowModel, useReactTable, type ColumnDef } from '@tanstack/react-table'
import { useState, type FormEvent } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { Empty, Loading, Notice, PageHeader, Pager, QueryFailure } from '../../shared/ui/page'
import { currentUserQuery } from '../auth/auth-api'
import {
  createDocument, deleteDocument, getDocument, knowledgeKey, listChunks, listDocuments, listVersions,
  statusLabels, uploadVersion, visibilityLabels, withdrawDocument,
  type KnowledgeDocument, type KnowledgeVersion, type UploadResult,
} from './knowledge-api'
import { IndexVersion, KnowledgeSearch } from './KnowledgeSearch'

const noDocuments: KnowledgeDocument[] = []
const statusTones: Record<KnowledgeDocument['status'], string | undefined> = { CHUNKED: 'ok', WITHDRAWN: 'warning', DELETED: 'danger' }

const documentColumns: ColumnDef<KnowledgeDocument>[] = [
  { accessorKey: 'title', header: '文档', cell: ({ row }) => (
    <span className="doc-title"><FileText size={16} aria-hidden />{row.original.title}</span>
  ) },
  { accessorKey: 'status', header: '状态', cell: ({ row }) => <span className="tag" data-tone={statusTones[row.original.status]}>{statusLabels[row.original.status]}</span> },
  { accessorKey: 'visibility', header: '可见性', cell: ({ row }) => visibilityLabels[row.original.visibility] },
  { id: 'open', header: '' },
]

export function KnowledgeWorkspace() {
  const user = useQuery(currentUserQuery)
  const admin = user.data?.roles.includes('ADMIN') ?? false
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string>()
  const [importing, setImporting] = useState(false)
  const documents = useQuery({
    queryKey: [...knowledgeKey, 'list', page],
    queryFn: ({ signal }) => listDocuments(page, signal),
  })
  const table = useReactTable({
    data: documents.data?.items ?? noDocuments, columns: documentColumns, getCoreRowModel: getCoreRowModel(),
    getRowId: row => row.id,
  })

  return (
    <main className="page">
      <PageHeader
        title="知识库"
        description="检索安全知识，查看文档版本和分析引用的原文片段。"
        actions={admin && <Button onPress={() => setImporting(true)}><Plus size={16} aria-hidden />导入文档</Button>}
      />
      <KnowledgeSearch />
      <div className="knowledge-split">
        <section className="panel" aria-labelledby="knowledge-list">
          <div className="panel-head"><h2 id="knowledge-list">知识文档</h2></div>
          {documents.isPending && <Loading label="正在读取文档" />}
          {documents.isError && <QueryFailure error={documents.error} retry={documents.refetch} />}
          {documents.isSuccess && (
            <>
              <Table variant="secondary" className="data-table">
                <Table.ScrollContainer>
                  <Table.Content aria-label="知识文档列表">
                    <Table.Header>
                      {table.getFlatHeaders().map(header => (
                        <Table.Column key={header.id} id={header.id} isRowHeader={header.id === 'title'}
                          className={header.id === 'visibility' ? 'compact-hidden' : undefined}>
                          {header.id === 'open' ? <span className="sr-only">操作</span> : flexRender(header.column.columnDef.header, header.getContext())}
                        </Table.Column>
                      ))}
                    </Table.Header>
                    <Table.Body renderEmptyState={() => (
                      <Empty icon={<BookOpen size={26} aria-hidden />} title="暂无可见文档"
                        hint={admin ? '点击右上角的“导入文档”，上传 Markdown 或 TXT 文件。' : '管理员共享文档后会显示在这里。'} />
                    )}>
                      {table.getRowModel().rows.map(row => (
                        <Table.Row key={row.id} id={row.id} data-selected-doc={row.id === selected}>
                          {row.getVisibleCells().map(cell => (
                            <Table.Cell key={cell.id} className={cell.column.id === 'visibility' ? 'compact-hidden' : undefined}>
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
      </div>

      <Drawer>
        <Drawer.Backdrop isOpen={selected !== undefined} onOpenChange={open => { if (!open) setSelected(undefined) }}>
          <Drawer.Content placement="right">
            <Drawer.Dialog className="side-dialog">
              <Drawer.CloseTrigger aria-label="关闭文档详情" />
              <Drawer.Header><Drawer.Heading>文档详情</Drawer.Heading></Drawer.Header>
              <Drawer.Body>{selected && <DocumentPanel key={selected} id={selected} admin={admin} />}</Drawer.Body>
            </Drawer.Dialog>
          </Drawer.Content>
        </Drawer.Backdrop>
      </Drawer>

      {admin && (
        <Drawer>
          <Drawer.Backdrop isOpen={importing} onOpenChange={setImporting}>
            <Drawer.Content placement="right">
              <Drawer.Dialog className="side-dialog">
                <Drawer.CloseTrigger aria-label="关闭导入" />
                <Drawer.Header><Drawer.Heading>导入知识文档</Drawer.Heading></Drawer.Header>
                <Drawer.Body>
                  <UploadForm create submitUpload={createDocument} onUploaded={async result => {
                    setPage(0)
                    setImporting(false)
                    setSelected(result.documentId)
                    await client.invalidateQueries({ queryKey: knowledgeKey })
                  }} />
                </Drawer.Body>
              </Drawer.Dialog>
            </Drawer.Content>
          </Drawer.Backdrop>
        </Drawer>
      )}
    </main>
  )
}

function DocumentPanel({ id, admin }: { id: string; admin: boolean }) {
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
    <>
      {document.isPending && <Loading label="正在读取文档详情" />}
      {document.isError && <QueryFailure error={document.error} retry={document.refetch} />}
      {document.isSuccess && current && (
        <div className="stack" style={{ overflowWrap: 'anywhere', gap: '1.5rem' }}>
          <div className="dossier-head">
            <span className="tag" data-tone={statusTones[current.status]} style={{ justifySelf: 'start' }}>{statusLabels[current.status]}</span>
            <h2>{current.title}</h2>
          </div>
          <dl className="facts">
            <div><dt>可见性</dt><dd>{visibilityLabels[current.visibility]}</dd></div>
            <div><dt>许可</dt><dd>{current.license}</dd></div>
            <div className="wide"><dt>来源</dt><dd>{current.source}</dd></div>
            <div className="wide"><dt>更新于（UTC）</dt><dd>{formatTime(current.updatedAt)}</dd></div>
          </dl>
          {lifecycle.isError && <Notice tone="error">{lifecycle.error.message}</Notice>}
          {lifecycle.isSuccess && <Notice tone="ok">文档状态已更新。</Notice>}

          <div className="stack-sm">
            <div className="sub-head"><h3>历史版本</h3></div>
            {versions.isPending && <Loading label="正在读取历史版本" />}
            {versions.isError && <QueryFailure error={versions.error} retry={versions.refetch} />}
            {versions.isSuccess && (
              <>
                {versions.data.items.length === 0 && <p className="muted">本页没有版本。</p>}
                <ul className="versions">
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
          </div>
          {selectedVersion && <ChunkPreview key={selectedVersion.id} id={id} version={selectedVersion} />}

          {admin && current.status !== 'DELETED' && (
            <details className="admin-zone">
              <summary>管理文档</summary>
              {current.status === 'CHUNKED' && (
                <div className="stack-sm">
                  <h4>上传新版本</h4>
                  <UploadForm submitUpload={form => uploadVersion(id, form)} onUploaded={async result => {
                    setVersionPage(0)
                    setSelectedVersion(result.version)
                    await client.invalidateQueries({ queryKey: knowledgeKey })
                  }} />
                </div>
              )}
              <div className="row">
                {current.status === 'CHUNKED' && (
                  <Button variant="outline" isDisabled={lifecycle.isPending}
                    onPress={() => { if (window.confirm('撤回后分析员将无法查看此文档。')) lifecycle.mutate('withdraw') }}>撤回文档</Button>
                )}
                <Button variant="danger-soft" isDisabled={lifecycle.isPending}
                  onPress={() => { if (window.confirm('标记为已删除并保留历史记录？')) lifecycle.mutate('delete') }}>逻辑删除</Button>
              </div>
            </details>
          )}
        </div>
      )}
    </>
  )
}

function ChunkPreview({ id, version }: { id: string; version: KnowledgeVersion }) {
  const [page, setPage] = useState(0)
  const chunks = useQuery({
    queryKey: [...knowledgeKey, id, 'chunks', version.id, page],
    queryFn: ({ signal }) => listChunks(id, version.id, page, signal),
  })
  return (
    <section className="stack-sm" aria-label="分块预览">
      <div className="sub-head"><h3>版本 {version.versionNumber} 的分块</h3><span>共 {version.chunkCount} 块</span></div>
      {chunks.isPending && <Loading label="正在读取分块" />}
      {chunks.isError && <QueryFailure error={chunks.error} retry={chunks.refetch} />}
      {chunks.isSuccess && (
        <>
          {chunks.data.items.length === 0 && <p className="muted">本页没有分块。</p>}
          <ol className="chunks">
            {chunks.data.items.map(chunk => (
              <li key={chunk.id}>
                <h4>第 {chunk.chunkIndex + 1} 块{chunk.headingPath.length > 0 && ` · ${chunk.headingPath.join(' / ')}`}</h4>
                <p className="hit-meta">原文 [{chunk.sourceStart}, {chunk.sourceEnd}) · {chunk.characterCount} 个码点</p>
                <pre className="tape">{chunk.content}</pre>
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
    <form className="form" onSubmit={submit}>
      {create && (
        <div className="fields">
          <label className="field">标题<input name="title" required maxLength={256} /></label>
          <label className="field">来源<input name="source" required maxLength={1000} /></label>
          <label className="field">许可<input name="license" required maxLength={1000} /></label>
          <label className="field">可见性<select name="visibility" defaultValue="RESTRICTED">
            <option value="RESTRICTED">仅管理员</option><option value="SHARED">共享</option>
          </select></label>
        </div>
      )}
      <label className="field">{create ? '知识文档文件' : '版本文件'} <small>.md 或 .txt，最多 256 KiB</small><input name="file" type="file" accept=".md,.txt" required /></label>
      <div><Button type="submit" isPending={upload.isPending}>{create ? '导入并分块' : '上传并分块'}</Button></div>
      {validation && <Notice tone="error">{validation}</Notice>}
      {upload.isError && <Notice tone="error">{upload.error.message}</Notice>}
      {upload.isSuccess && !validation && (
        <Notice tone="ok">
          {upload.data.duplicate ? '内容重复，已返回原版本。' : '已保存并分块。'} 版本 {upload.data.version.versionNumber} · {upload.data.version.chunkCount} 块 · {upload.data.version.characterCount} 字符
        </Notice>
      )}
    </form>
  )
}

