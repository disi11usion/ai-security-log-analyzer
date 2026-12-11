import { Button, Spinner } from '@heroui/react'
import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Notice } from '../../shared/ui/page'
import { importSshText } from './ingestion-api'

const syntheticSample = [
  ...Array.from({ length: 5 }, (_, index) =>
    `Dec  8 07:00:${String(index * 5).padStart(2, '0')} demo-host sshd[421]: Failed password for invalid user demo from 192.0.2.85 port 55200 ssh2`,
  ),
  '2026-12-08T07:00:25Z demo-host sshd[422]: Accepted publickey for demo from 192.0.2.85 port 55201 ssh2',
  'Dec  8 07:00:30 demo-host sshd[423]: unsupported sample line',
].join('\n')

export function SshTextImport({ onImported }: { onImported: () => Promise<void> }) {
  const [text, setText] = useState('')
  const [sourceKey, setSourceKey] = useState('ssh-text-sample')
  const [year, setYear] = useState('')
  const [zone, setZone] = useState('UTC')
  const mutation = useMutation({ mutationFn: importSshText, onSuccess: onImported })

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (text.trim() && !mutation.isPending) {
      mutation.mutate({ text, sourceKey: sourceKey.trim(), year, zone: zone.trim() })
    }
  }

  return (
    <form onSubmit={submit} className="form">
      <p className="muted">只使用合成日志。传统 syslog 时间不含年份，需要补充年份和时区。文本行没有事件 ID，重复提交会再次入库。</p>
      <div className="fields">
        <label className="field">来源<input required value={sourceKey} onChange={(event) => setSourceKey(event.target.value)} maxLength={80} /></label>
        <label className="field">年份<input type="number" min={1970} max={9999} value={year} onChange={(event) => setYear(event.target.value)} /></label>
        <label className="field">时区<input value={zone} onChange={(event) => setZone(event.target.value)} maxLength={64} /></label>
      </div>
      <label className="field">日志文本 <small>每批最多 100 行、64 KiB</small>
        <textarea rows={8} required value={text} onChange={(event) => setText(event.target.value)} maxLength={65536} spellCheck={false} />
      </label>
      <div className="row">
        <Button type="submit" isDisabled={!text.trim() || !sourceKey.trim()} isPending={mutation.isPending}>
          {mutation.isPending && <Spinner size="sm" />}导入 SSH 日志
        </Button>
        <Button variant="outline" onPress={() => { setText(syntheticSample); setYear('2026'); setZone('UTC') }} isDisabled={mutation.isPending}>填入合成样本</Button>
      </div>
      {mutation.isError && <Notice tone="error">{mutation.error.message}</Notice>}
      {mutation.isSuccess && (
        <div className="stack-sm">
          <Notice tone="ok">共 {mutation.data.total} 条：入库 {mutation.data.accepted}，拒绝 {mutation.data.rejected}，更新告警 {mutation.data.alertsUpdated}。</Notice>
          {mutation.data.errors.length > 0 && (
            <ul className="line-errors" aria-label="拒绝原因">
              {mutation.data.errors.map((item) => <li key={item.line}>第 {item.line} 行：{item.reason}</li>)}
            </ul>
          )}
        </div>
      )}
    </form>
  )
}
