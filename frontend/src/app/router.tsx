import { Button } from '@heroui/react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { createRootRoute, createRoute, createRouter, Link, Navigate, Outlet } from '@tanstack/react-router'
import { ShieldCheck } from 'lucide-react'
import { AlertWorkspace } from '../features/alerts/AlertWorkspace'
import { LoginPage } from '../features/auth/LoginPage'
import { currentUserQuery, logout } from '../features/auth/auth-api'
import { KnowledgeWorkspace } from '../features/knowledge/KnowledgeWorkspace'
import { LogExplorer } from '../features/logs/LogExplorer'
import { clearSession } from './query-client'

function AuthenticatedWorkspace() {
  const user = useQuery(currentUserQuery)
  const signOut = useMutation({ mutationFn: logout, onSuccess: clearSession })

  if (user.isPending) return <main className="shell session-notice" role="status">正在检查会话…</main>
  if (user.isError) return (
    <main className="shell session-notice">
      <p role="alert">{user.error.message}</p>
      <Button onPress={() => void user.refetch()}>重试</Button>
    </main>
  )
  if (!user.data) return <Navigate to="/login" replace />

  return (
    <>
      <header className="site-header">
        <div className="shell site-navigation">
          <div className="flex items-center gap-3">
            <span className="brand-icon"><ShieldCheck size={21} aria-hidden /></span>
            <span className="brand">安全日志分析</span>
          </div>
          <nav aria-label="主导航">
            <Link to="/" activeOptions={{ exact: true }}>告警工作台</Link>
            <Link to="/logs">日志查询</Link>
            <Link to="/knowledge">知识库</Link>
          </nav>
          <div className="session-controls">
            <span>{user.data.username} · {user.data.roles.join(' / ')}</span>
            <Button size="sm" variant="secondary" onPress={() => signOut.mutate()} isPending={signOut.isPending}>
              退出登录
            </Button>
          </div>
        </div>
      </header>
      {signOut.error && <p className="shell session-error" role="alert">{signOut.error.message}</p>}
      <Outlet />
    </>
  )
}

const rootRoute = createRootRoute({ component: Outlet })
const loginRoute = createRoute({ getParentRoute: () => rootRoute, path: '/login', component: LoginPage })
const workspaceRoute = createRoute({
  getParentRoute: () => rootRoute,
  id: 'authenticated',
  component: AuthenticatedWorkspace,
})
const alertsRoute = createRoute({ getParentRoute: () => workspaceRoute, path: '/', component: AlertWorkspace })
const logsRoute = createRoute({ getParentRoute: () => workspaceRoute, path: '/logs', component: LogExplorer })

const knowledgeRoute = createRoute({ getParentRoute: () => workspaceRoute, path: '/knowledge', component: KnowledgeWorkspace })

export const router = createRouter({
  routeTree: rootRoute.addChildren([loginRoute, workspaceRoute.addChildren([alertsRoute, logsRoute, knowledgeRoute])]),
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
