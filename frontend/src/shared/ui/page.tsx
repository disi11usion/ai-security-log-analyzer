import { Button, Spinner } from '@heroui/react'
import { CircleAlert, CircleCheck, Info } from 'lucide-react'
import type { ReactNode } from 'react'

export function PageHeader({ title, description, actions }: { title: string; description: string; actions?: ReactNode }) {
  return (
    <header className="page-header">
      <div>
        <h1>{title}</h1>
        <p>{description}</p>
      </div>
      {actions && <div className="page-actions">{actions}</div>}
    </header>
  )
}

export function Loading({ label }: { label: string }) {
  return <p className="state-line" role="status"><Spinner size="sm" />{label}</p>
}

export function QueryFailure({ error, retry, retryLabel = '重试' }: { error: Error; retry: () => unknown; retryLabel?: string }) {
  return (
    <div className="state-line">
      <Notice tone="error">{error.message}</Notice>
      <Button size="sm" variant="outline" onPress={() => void retry()}>{retryLabel}</Button>
    </div>
  )
}

const icons = { ok: CircleCheck, error: CircleAlert, info: Info }

export function Notice({ tone, children }: { tone: keyof typeof icons; children: ReactNode }) {
  const Icon = icons[tone]
  return (
    <p className="notice" data-tone={tone} role={tone === 'error' ? 'alert' : 'status'}>
      <Icon size={16} aria-hidden /><span>{children}</span>
    </p>
  )
}

export function Empty({ icon, title, hint }: { icon: ReactNode; title: string; hint: string }) {
  return <div className="empty">{icon}<p>{title}</p><span>{hint}</span></div>
}

export function Pager({ page, hasNext, change, label, isBusy = false }: {
  page: number; hasNext: boolean; change: (page: number) => void; label: string; isBusy?: boolean
}) {
  if (page === 0 && !hasNext) return null
  return (
    <div className="panel-foot">
      <span aria-live="polite">{label}第 {page + 1} 页</span>
      <div className="row">
        <Button size="sm" variant="outline" isDisabled={page === 0} onPress={() => change(page - 1)}>上一页{label}</Button>
        <Button size="sm" variant="outline" isDisabled={!hasNext || isBusy} onPress={() => change(page + 1)}>下一页{label}</Button>
      </div>
    </div>
  )
}
