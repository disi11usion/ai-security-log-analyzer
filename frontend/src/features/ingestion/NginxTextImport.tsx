import { Button, Spinner } from '@heroui/react'
import { useMutation } from '@tanstack/react-query'
import { FileText } from 'lucide-react'
import { useState } from 'react'
import { formatTime } from '../../shared/time/format-time'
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
  const mutation = useMutation({ mutationFn: importNginxText, onSuccess: onImported })
  const result = mutation.data

  return (
    <details className="text-import">
      <summary><FileText size={18} aria-hidden />导入 Nginx 文本日志</summary>
      <form className="text-import-form" onSubmit={event => {
        event.preventDefault()
        if (text.trim() && !mutation.isPending) mutation.mutate({ text, sourceKey: sourceKey.trim() })
      }}>
        <p className="muted">粘贴本机合成的 Combined 日志，每批最多 100 行、64 KiB。入库前会移除查询串并脱敏路径。文本重放会重新计数。</p>
        <div className="import-fields">
          <label>来源<input required value={sourceKey} onChange={event => setSourceKey(event.target.value)} maxLength={80} /></label>
        </div>
        <label>Nginx 日志文本<textarea rows={7} required value={text} onChange={event => setText(event.target.value)} maxLength={65536} /></label>
        <div className="flex flex-wrap gap-2">
          <Button variant="outline" onPress={() => setText(sample)} isDisabled={mutation.isPending}>填入 Nginx 合成样本</Button>
          <Button type="submit" isDisabled={!text.trim() || !sourceKey.trim()} isPending={mutation.isPending}>
            {mutation.isPending && <Spinner size="sm" />}导入 Nginx 日志
          </Button>
        </div>
        {mutation.isError && <p className="notice error" role="alert">{mutation.error.message}</p>}
        {result && (
          <div>
            <p className="notice success" role="status">
              共 {result.total} 条，入库 {result.accepted} 条，拒绝 {result.rejected} 条，重复 {result.duplicate} 条，更新告警 {result.alertsUpdated} 条。
            </p>
            {result.errors.length > 0 && (
              <ul className="line-errors" aria-label="Nginx 拒绝原因">
                {result.errors.map(item => <li key={item.line}>第 {item.line} 行 · {item.reason}</li>)}
              </ul>
            )}
            {result.preview.length > 0 && (
              <div>
                <h3 className="evidence-heading">解析结果（前 {result.preview.length} 条）</h3>
                <ul className="evidence-list">
                  {result.preview.map((event, index) => (
                    <li key={index}>
                      <code>{event.http.method} {event.http.path} · {event.http.status}</code>
                      <span>{event.sourceIp} · {formatTime(event.eventTime)} UTC</span>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>
        )}
      </form>
    </details>
  )
}
