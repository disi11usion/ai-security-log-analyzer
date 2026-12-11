import { Button } from '@heroui/react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { createRootRoute, createRoute, createRouter, Link, Navigate, Outlet } from '@tanstack/react-router'
import { BookOpen, LogOut, ScrollText, ShieldCheck, Siren } from 'lucide-react'
import { AlertWorkspace } from '../features/alerts/AlertWorkspace'
import { LoginPage } from '../features/auth/LoginPage'
import { currentUserQuery, logout } from '../features/auth/auth-api'
import { KnowledgeWorkspace } from '../features/knowledge/KnowledgeWorkspace'
import { LogExplorer } from '../features/logs/LogExplorer'
import { Notice } from '../shared/ui/page'
import { clearSession } from './query-client'

const roleLabels: Record<string, string> = { ADMIN: '管理员', ANALYST: '分析员' }

function AuthenticatedWorkspace() {
  const user = useQuery(currentUserQuery)
  const signOut = useMutation({ mutationFn: logout, onSuccess: clearSession })

  if (user.isPending) return <main className="session-notice" role="status">正在检查会话…</main>
  if (user.isError) return (
    <main className="session-notice">
      <p role="alert">{user.error.message}</p>
      <Button onPress={() => void user.refetch()}>重试</Button>
    </main>
  )
  if (!user.data) return <Navigate to="/login" replace />

  return (
    <div className="app">
      <aside className="rail">
        <div className="rail-brand">
          <span className="rail-mark"><ShieldCheck size={16} aria-hidden /></span>
          <strong>安全日志分析</strong>
        </div>
        <nav aria-label="主导航">
          <Link to="/" activeOptions={{ exact: true }}><Siren size={18} aria-hidden />告警</Link>
          <Link to="/logs"><ScrollText size={18} aria-hidden />日志</Link>
          <Link to="/knowledge"><BookOpen size={18} aria-hidden />知识库</Link>
        </nav>
        <div className="rail-user">
          <p>{user.data.username}</p>
          <span>{user.data.roles.map(role => roleLabels[role] ?? role).join('、')}</span>
          <Button size="sm" variant="ghost" onPress={() => signOut.mutate()} isPending={signOut.isPending}>
            <LogOut size={15} aria-hidden />退出登录
          </Button>
        </div>
      </aside>
      <div>
        {signOut.error && <div className="page" style={{ paddingBottom: 0 }}><Notice tone="error">{signOut.error.message}</Notice></div>}
        <Outlet />
      </div>
    </div>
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
