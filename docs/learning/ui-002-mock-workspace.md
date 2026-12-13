# UI-002 · 从告警进入本地 Mock 分析

2026-12-13，基于 `dev@27fed0d`。这次覆盖 FR-AUTH-01、FR-LOG-02/06、FR-DET-02 和 FR-AI-01/03/04 的现有前端路径，验证 AT-06 的 Mock 部分。

## 从哪里读代码

- [路由与导航](../../frontend/src/app/router.tsx)、[导航布局](../../frontend/src/shared/styles/layout.css)和[公用样式](../../frontend/src/shared/styles/workspace.css)控制登录卡片、桌面侧栏、移动导航、抽屉和表格。
- [告警中心](../../frontend/src/features/alerts/AlertWorkspace.tsx)和[分析页](../../frontend/src/features/analysis/AnalysisWorkspace.tsx)共享[告警列表与规则](../../frontend/src/features/alerts/useAlertCatalog.ts)及[合成样本导入](../../frontend/src/features/ingestion/SampleImport.tsx)。
- [分析组件](../../frontend/src/features/analysis/AlertAnalysis.tsx)负责提交和轮询。[展示逻辑](../../frontend/src/features/analysis/analysis-display.ts)及[测试](../../frontend/tests/analysis-display.test.ts)负责选择和计时边界。

## 五个设计取舍

1. **给常用操作独立入口。** 在告警抽屉中可一边看日志一边分析。在独立页面里，用户可以切换告警和同一告警的多次分析。两处复用同一个 React 组件，避免两套状态机对失败和重试给出不同解释。
2. **明确用户选择。** 规则按编码与告警关联，页面按窗口起点降序排列。首次打开分析页默认选择最新窗口，并把 ID 固定到路由。指定 ID 必须出现在当前会话的告警列表中，否则等待用户重选。服务端仍对每个请求鉴权。全量列表适合当前合成数据规模。
3. **分开组件状态和远端状态。** React 的 `key={current.id}` 使切换告警时重置页码、选中记录和请求键。TanStack Query 的查询键按告警、记录和页码隔离。详情离开页面后不保留缓存，代价是返回时需要重新读取，便于复核知识可见性。
4. **分开重试和重新分析。** 点击按钮才向 `POST /api/v1/alerts/{id}/analyses` 提交带 CSRF 和幂等键的请求。同一组件内提交报错后重试沿用原键，成功后重分析使用新键。列表和详情只在存在进行中任务时每秒轮询。读取失败可单独重试，避免重复创建任务。
5. **保留证据边界。** 展示规则严重度、模型评估、观察事实和未确认假设。证据别名对应日志，知识别名对应来源、版本、分块与原文区间。文本通过 React 文本节点展示。耗时取服务端完成时间减创建时间，包含排队，未完成或时间异常时省略。

## 如何复验

在 `frontend/` 运行 `bun test` 和 `bun run build`。本次 4 个测试、9 个断言通过，覆盖空态、指定告警、失效 ID、跨时区时间差、未完成和异常时间。类型检查和构建通过，主 JS 约 773 kB，Vite 仍提示超过 500 kB。

本机用临时 Chrome 自动化访问 Vite 生产预览、Spring Boot 和全新 PostgreSQL 19.0、pgvector 1.0.0。9 个迁移成功。以下场景在 1280 和 390 像素视口组合验证，自动化脚本仅用于本次本地检查。

| 操作 | 实测 |
|---|---|
| 未登录进入、登录、退出 | 返回登录页，登录后进入告警中心，退出后回到登录页 |
| 导入 SSH 样本，随后填入 Nginx 合成样本 | 5 条 SSH 证据，21 条 Nginx 入库，共 2 条告警。中危筛选在只有 SSH 时显示空态 |
| 选择告警，分析、重分析、切回历史、切换告警 | 两次记录可选，另一条告警保持独立。可展开统计并查看摘要 |
| 日志按 IP 查询，展开手机端时间条件 | 26 条筛至 5 条，逆序时间被拦截，清除后恢复 26 条，可打开详情 |
| 导入共享 Markdown 并构建索引，重新分析 SSH | 3 条证据引用，1 条知识引用，可展开核对原文区间和版本 |
| 访问失效告警链接 | 等待重新选择，未显示开始分析按钮 |
| 模拟分析详情 HTTP 503，点击重试读取 | 失败时隐藏旧摘要，重试后恢复已观察事实 |

## 练习与面试

独立练习是给历史记录增加一个仅在当前页生效的「只看失败」筛选。先写出空页、切换告警、原选中记录被筛掉这三种情况下的测试。

- 为什么切换告警需要同时考虑 React 的 key 和 TanStack Query 的 queryKey？
- 如果请求已在服务端成功但浏览器超时，使用新幂等键会发生什么？
- 如何验证模型引用的片段仍属于用户有权读取的文档版本？
- 如何把任务总耗时拆成排队、检索和生成耗时？当前缺少哪些服务端时间点？

## 边界

本次使用本地默认 Mock，未验证真实模型、Token、费用、跨浏览器兼容性和生产监控。浏览器页面不提供供应商切换。真实调用仍受 AI-002C 和单独授权约束。建议提交信息为 `feat(ui): refresh the workspace and add a dedicated mock analysis view`。
