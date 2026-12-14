import { Button } from '@heroui/react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { createRootRoute, createRoute, createRouter, Link, Navigate, Outlet, useRouterState } from '@tanstack/react-router'
import { useState } from 'react'
import { Bell, BookOpen, ChevronRight, LogOut, PanelLeft, ScrollText, ShieldCheck, Sparkles } from 'lucide-react'
import { AlertWorkspace } from '../features/alerts/AlertWorkspace'
import { AnalysisWorkspace } from '../features/analysis/AnalysisWorkspace'
import { LoginPage } from '../features/auth/LoginPage'
import { currentUserQuery, logout } from '../features/auth/auth-api'
import { KnowledgeWorkspace } from '../features/knowledge/KnowledgeWorkspace'
import { LogExplorer } from '../features/logs/LogExplorer'
import { Notice } from '../shared/ui/page'
import { clearSession } from './query-client'

const roleLabels: Record<string, string> = { ADMIN: '管理员', ANALYST: '分析员' }

const navigation = [
  { to: '/', icon: Bell, label: '告警中心' },
  { to: '/logs', icon: ScrollText, label: '日志查询' },
  { to: '/analysis', icon: Sparkles, label: 'AI 分析' },
  { to: '/knowledge', icon: BookOpen, label: '知识库' },
] as const

function AuthenticatedWorkspace() {
  const [collapsed, setCollapsed] = useState(false)
  const path = useRouterState({ select: state => state.location.pathname })
  const current = navigation.find(item => item.to === path) ?? navigation[0]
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
    <div className="app" data-collapsed={collapsed}>
      <aside className="rail">
        <Link className="rail-brand" to="/" aria-label="安全日志分析首页">
          <span className="rail-mark"><ShieldCheck size={18} aria-hidden /></span>
          <strong>安全日志分析</strong>
        </Link>
        <nav aria-label="主导航">
          {navigation.map(({ to, label, icon: Icon }) => (
            <Link key={to} to={to} activeOptions={{ exact: true, includeSearch: false }} aria-label={label} title={label}>
              <Icon size={18} aria-hidden /><span>{label}</span>
            </Link>
          ))}
        </nav>
        <div className="rail-user">
          <span className="avatar" aria-hidden>{user.data.username.slice(0, 1).toUpperCase()}</span>
          <div>
            <p>{user.data.username}</p>
            <small>{user.data.roles.map(role => roleLabels[role] ?? role).join('、')}</small>
          </div>
          <Button size="sm" variant="ghost" isIconOnly aria-label="退出登录"
            onPress={() => signOut.mutate()} isPending={signOut.isPending}>
            <LogOut size={16} aria-hidden />
          </Button>
        </div>
      </aside>
      <div className="workspace">
        <div className="toolbar">
          <Button size="sm" variant="ghost" isIconOnly aria-label={collapsed ? '展开侧栏' : '收起侧栏'}
            aria-expanded={!collapsed} onPress={() => setCollapsed(!collapsed)}><PanelLeft aria-hidden /></Button>
          <span>工作空间</span><ChevronRight size={14} aria-hidden />
          <strong><current.icon size={16} aria-hidden />{current.label}</strong>
        </div>
        {signOut.error && <div className="page" style={{ paddingBottom: 0 }}><Notice tone="error">{signOut.error.message}</Notice></div>}
        <Outlet key={JSON.stringify(user.data)} />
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

const analysisRoute = createRoute({
  getParentRoute: () => workspaceRoute,
  path: '/analysis',
  validateSearch: (search): { alert?: string } => ({
    alert: search.alert === undefined ? undefined : typeof search.alert === 'string' ? search.alert : '',
  }),
  component: () => <AnalysisWorkspace alertId={analysisRoute.useSearch().alert} />,
})

export const router = createRouter({
  routeTree: rootRoute.addChildren([loginRoute, workspaceRoute.addChildren([alertsRoute, logsRoute, analysisRoute, knowledgeRoute])]),
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
