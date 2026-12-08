import { createRootRoute, createRoute, createRouter, Link, Outlet } from '@tanstack/react-router'
import { ShieldCheck } from 'lucide-react'
import { AlertWorkspace } from '../features/alerts/AlertWorkspace'
import { LogExplorer } from '../features/logs/LogExplorer'

const rootRoute = createRootRoute({
  component: () => (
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
          </nav>
          <span className="local-label"><span />本地演示</span>
        </div>
      </header>
      <Outlet />
    </>
  ),
})

const alertsRoute = createRoute({ getParentRoute: () => rootRoute, path: '/', component: AlertWorkspace })
const logsRoute = createRoute({ getParentRoute: () => rootRoute, path: '/logs', component: LogExplorer })

export const router = createRouter({ routeTree: rootRoute.addChildren([alertsRoute, logsRoute]) })

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
