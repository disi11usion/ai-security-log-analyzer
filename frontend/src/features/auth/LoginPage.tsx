import { Button } from '@heroui/react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate } from '@tanstack/react-router'
import { ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { HttpError } from '../../shared/api/http-client'
import { Notice } from '../../shared/ui/page'
import { currentUserQuery, login } from './auth-api'

export function LoginPage() {
  const currentUser = useQuery(currentUserQuery)
  const client = useQueryClient()
  const [visible, setVisible] = useState(false)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const signIn = useMutation({
    mutationFn: () => login(username, password),
    onSuccess: () => client.invalidateQueries({ queryKey: currentUserQuery.queryKey }),
    onSettled: () => {
      setPassword('')
      setVisible(false)
    },
  })

  if (currentUser.data) return <Navigate to="/" replace />

  return (
    <main className="login">
      <section className="login-main" aria-labelledby="login-title">
        <form className="login-form form" onSubmit={event => {
          event.preventDefault()
          signIn.mutate()
        }}>
          <div>
            <span className="rail-mark"><ShieldCheck size={24} aria-hidden /></span>
            <h1 id="login-title">安全日志分析</h1>
            <p>使用本地账号登录工作空间</p>
          </div>
          <label className="field">用户名
            <input placeholder="输入用户名" autoComplete="username" value={username} onChange={event => setUsername(event.target.value)}
                   maxLength={64} required />
          </label>
          <div className="field">
            <label htmlFor="password">密码</label>
            <div className="password">
              <input id="password" placeholder="输入密码" type={visible ? 'text' : 'password'} autoComplete="current-password" value={password}
                   onChange={event => setPassword(event.target.value)} required />
              <Button type="button" isIconOnly variant="ghost" size="sm" aria-label={visible ? '隐藏密码' : '显示密码'}
                onPress={() => setVisible(!visible)}>{visible ? <EyeOff /> : <Eye />}</Button>
            </div>
          </div>
          {signIn.error && <Notice tone="error">{signIn.error instanceof HttpError && signIn.error.status === 401
            ? '用户名或密码错误，或账号已停用。' : signIn.error.message}</Notice>}
          {!signIn.error && currentUser.isError && <Notice tone="error">{currentUser.error.message}</Notice>}
          <Button type="submit" variant="primary" fullWidth isPending={signIn.isPending} isDisabled={currentUser.isPending}>
            登录 <ArrowRight aria-hidden />
          </Button>
        </form>
      </section>
    </main>
  )
}
