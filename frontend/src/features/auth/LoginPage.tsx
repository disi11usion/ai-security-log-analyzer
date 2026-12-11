import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate } from '@tanstack/react-router'
import { useState } from 'react'
import { HttpError } from '../../shared/api/http-client'
import { Notice } from '../../shared/ui/page'
import { currentUserQuery, login } from './auth-api'

// The investigation path this workspace supports, in order.
const flow = [
  '导入 SSH 与 Nginx 日志，统一解析入库',
  '固定窗口规则命中后生成告警，保留日志证据',
  '检索安全知识库，生成带引用的分析建议',
]

export function LoginPage() {
  const currentUser = useQuery(currentUserQuery)
  const client = useQueryClient()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const signIn = useMutation({
    mutationFn: () => login(username, password),
    onSuccess: () => client.invalidateQueries({ queryKey: currentUserQuery.queryKey }),
    onSettled: () => setPassword(''),
  })

  if (currentUser.data) return <Navigate to="/" replace />

  return (
    <main className="login">
      <section className="login-aside">
        <div>
          <h1><span>从日志到证据，</span><span>再到判断</span></h1>
          <p>本地安全日志分析工作台。检测规则独立于 AI 运行，AI 只负责解释和建议，不会执行任何处置操作。</p>
        </div>
        <ol className="login-flow">
          {flow.map((step, index) => <li key={step}><b>{index + 1}</b><span>{step}</span></li>)}
        </ol>
      </section>
      <section className="login-main" aria-labelledby="login-title">
        <form className="login-form form" onSubmit={event => {
          event.preventDefault()
          signIn.mutate()
        }}>
          <div>
            <h2 id="login-title">登录</h2>
            <p>使用本地账号访问告警、日志和知识库。</p>
          </div>
          <label className="field">用户名
            <input autoComplete="username" value={username} onChange={event => setUsername(event.target.value)}
                   maxLength={64} required />
          </label>
          <label className="field">密码
            <input type="password" autoComplete="current-password" value={password}
                   onChange={event => setPassword(event.target.value)} required />
          </label>
          {signIn.error && <Notice tone="error">{signIn.error instanceof HttpError && signIn.error.status === 401
            ? '用户名或密码错误，或账号已停用。' : signIn.error.message}</Notice>}
          {!signIn.error && currentUser.isError && <Notice tone="error">{currentUser.error.message}</Notice>}
          <Button type="submit" variant="primary" fullWidth isPending={signIn.isPending} isDisabled={currentUser.isPending}>
            登录
          </Button>
        </form>
      </section>
    </main>
  )
}
