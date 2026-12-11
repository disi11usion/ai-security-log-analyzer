# UI-001 前端视觉与交互重做

本次只改前端的视觉和交互结构，不改 API 契约、后端和数据库。HeroUI、TanStack Router/Query/Table 和 Tailwind 4 保持不变，没有新增依赖。

## 源码入口

- 全局样式与设计令牌：[workspace.css](../../frontend/src/shared/styles/workspace.css)
- 共享页面组件（标题、加载、错误、提示、空状态、分页）：[page.tsx](../../frontend/src/shared/ui/page.tsx)
- 应用外壳（左侧导航栏）：[router.tsx](../../frontend/src/app/router.tsx)
- 告警列表与调查抽屉：[AlertWorkspace.tsx](../../frontend/src/features/alerts/AlertWorkspace.tsx)
- 导入抽屉（示例 / SSH / Nginx 三个标签页）：[ImportPanel.tsx](../../frontend/src/features/ingestion/ImportPanel.tsx)

## 设计决策

1. **颜色只表达风险和状态。** 按钮等操作统一使用墨色（`--ink`），红色只给高严重度、认证失败和错误，琥珀色只给中严重度和 4xx。这样颜色本身就是信息，扫一眼列表就能看出风险分布。HeroUI 的 `--accent` 等变量被覆盖为墨色，组件仍走 HeroUI 自己的样式体系。
2. **不可信文本放在“tape”上。** 日志字段、知识分块、AI 生成的假设和摘要统一用 `.tape`（等宽字体、浅底、左侧竖线）展示，让“这段内容来自外部、不可信”在视觉上可见。所有内容仍通过 React 文本节点渲染，代码里没有 `dangerouslySetInnerHTML`；截图验证中 `<script>` 片段按原文显示。
3. **命中次数对照规则阈值。** 告警表的“命中 / 阈值”列用一条刻度条展示：竖线是阈值，填充是命中次数，刻度固定在 1/3 处，所以 3 倍阈值以内都能分辨。数据来自已有的 `/rules` 接口（`threshold`），不需要新接口。
4. **导入从主页面移到抽屉。** 原先样本导入和两个文本导入表单堆在告警表上方。现在告警表是页面主体，导入通过“导入日志”按钮打开抽屉。三个标签页使用 `shouldForceMount` 保持挂载，切换标签不会丢失草稿和导入结果，非活动面板用 `[inert]` 隐藏。
5. **调查抽屉先证据、后结论。** 抽屉顺序是：告警摘要 → 日志证据（时间列 + tape）→ Mock 分析。“已观察事实”用实线框，“待验证假设”用虚线框，把事实和推测分开。

## 与 LOG-003A 的关系

LOG-003A 会让导入 API 返回批次和检测状态，告警改为异步生成。本次没有围绕同步返回的 `alertsUpdated` 新建 UI，只保留原有的一行统计文本，等 LOG-003A 契约落地后再替换为批次状态。

## 测试与实际结果

- `bun run build`：类型检查和构建通过。Vite 仍提示主包超过 500 kB，与改动前一致。
- 用临时的合成 mock 服务（不进仓库）启动 Vite，在 1440×900 和 375×812 下检查登录、告警、调查抽屉、Mock 分析、导入抽屉、日志、知识库检索和分块预览。
- 未连接真实后端和数据库，未运行浏览器自动化测试。

## 练习

给告警表增加“按严重度筛选”的分段控件（全部 / 高 / 中），筛选在前端完成，并保持现有排序。提示：TanStack Table 的 `getFilteredRowModel` 和列的 `filterFn`。

## 面试问题

1. 为什么要把“颜色只表达状态”作为设计约束？它对可访问性有什么要求（例如不能只靠颜色区分）？
2. 渲染日志和 LLM 输出这类不可信文本时，前端有哪些 XSS 风险点？React 默认防住了哪些，没防住哪些？
3. Tabs 面板强制挂载和按需挂载各有什么代价？
4. 覆盖组件库的设计令牌和直接写组件样式，各自的维护成本如何？

## 限制

- 只有浅色主题。
- 移动端数据表依赖横向滚动。
- 截图基于 mock 数据，真实数据下的长文本和极端数值还需在联调时复查。

建议提交信息：`feat(frontend): redesign workspace UI with risk-first visual system`
