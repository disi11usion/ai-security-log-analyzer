import { Button, Spinner } from '@heroui/react'
import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
import { QueryFailure } from '../../shared/ui/page'
import { submission } from './batch'
import { BatchStatus } from './BatchStatus'
import { importNginxText } from './ingestion-api'

const sample = [
  ...Array.from({ length: 20 }, (_, index) =>
    `192.0.2.86 - - [08/Dec/2026:18:01:${String(index).padStart(2, '0')} +1100] "GET /api/v1/users/42?view=demo HTTP/1.1" 404 12 "-" "Local demo"`,
  ),
  '2001:db8::86 - - [08/Dec/2026:18:01:20 +1100] "GET /health HTTP/2.0" 200 12 "-" "Local demo"',
  '无效的合成示例',
].join('\n')

export function NginxTextImport({ onImported }: { onImported: () => Promise<void> }) {
  const [text, setText] = useState('')
  const [sourceKey, setSourceKey] = useState('nginx-sample')
  const mutation = useMutation({ mutationFn: (send: () => ReturnType<typeof importNginxText>) => send(), retry: false, onSuccess: onImported })
  const result = mutation.data

  return (
    <form className="form" onSubmit={event => {
      event.preventDefault()
      if (text.trim() && !mutation.isPending) mutation.mutate(submission(key => importNginxText({ text, sourceKey: sourceKey.trim() }, key)))
    }}>
      <p className="muted">粘贴合成的 Combined 格式日志。入库前会移除查询串并脱敏路径。文本重放会重新计数。</p>
      <div className="fields">
        <label className="field">来源<input required value={sourceKey} onChange={event => setSourceKey(event.target.value)} maxLength={80} /></label>
      </div>
      <label className="field">日志文本 <small>每批最多 100 行、64 KiB</small>
        <textarea rows={8} required value={text} onChange={event => setText(event.target.value)} maxLength={65536} spellCheck={false} />
      </label>
      <div className="row">
        <Button type="submit" isDisabled={!text.trim() || !sourceKey.trim()} isPending={mutation.isPending}>
          {mutation.isPending && <Spinner size="sm" />}导入 Nginx 日志
        </Button>
        <Button variant="outline" onPress={() => setText(sample)} isDisabled={mutation.isPending}>填入合成样本</Button>
      </div>
      {mutation.isError && <QueryFailure error={mutation.error} retryLabel="重试原导入" retry={() => mutation.mutate(mutation.variables)} />}
      {result && (
        <div className="stack">
          <BatchStatus receipt={mutation.data} refresh={onImported} />
          {result.errors.length > 0 && (
            <ul className="line-errors" aria-label="Nginx 拒绝原因">
              {result.errors.map(item => <li key={item.line}>第 {item.line} 行：{item.reason}</li>)}
            </ul>
          )}
          {result.preview.length > 0 && (
            <div className="stack-sm">
              <div className="sub-head"><h3>解析结果</h3><span>前 {result.preview.length} 条 · 时间为 UTC</span></div>
              <ol className="timeline">
                {result.preview.map((event, index) => (
                  <li key={index}>
                    <time dateTime={event.eventTime}>{formatTime(event.eventTime)}</time>
                    <code className="tape">{event.sourceIp}  {event.http.method} {event.http.path}  {event.http.status}</code>
                  </li>
                ))}
              </ol>
            </div>
          )}
        </div>
      )}
    </form>
  )
}
