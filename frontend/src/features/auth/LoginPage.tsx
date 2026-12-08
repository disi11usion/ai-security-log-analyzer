import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate } from '@tanstack/react-router'
import { ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { HttpError } from '../../shared/api/http-client'
import { currentUserQuery, login } from './auth-api'
import './auth.css'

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
    <main className="auth-page">
      <section className="auth-panel" aria-labelledby="login-title">
        <span className="brand-icon"><ShieldCheck size={21} aria-hidden /></span>
        <h1 id="login-title">登录安全日志分析</h1>
        <p>使用本地账号访问告警和日志。</p>
        <form onSubmit={event => {
          event.preventDefault()
          signIn.mutate()
        }}>
          <label>用户名
            <input autoComplete="username" value={username} onChange={event => setUsername(event.target.value)}
                   maxLength={64} required />
          </label>
          <label>密码
            <input type="password" autoComplete="current-password" value={password}
                   onChange={event => setPassword(event.target.value)} required />
          </label>
          {signIn.error && <p role="alert">{signIn.error instanceof HttpError && signIn.error.status === 401
            ? '用户名或密码错误，或账号已停用。' : signIn.error.message}</p>}
          {!signIn.error && currentUser.isError && <p role="alert">{currentUser.error.message}</p>}
          <Button type="submit" variant="primary" isPending={signIn.isPending} isDisabled={currentUser.isPending}>
            登录
          </Button>
        </form>
      </section>
    </main>
  )
}
