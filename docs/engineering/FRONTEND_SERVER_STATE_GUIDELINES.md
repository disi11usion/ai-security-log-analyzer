# 前端服务器状态规范 · REV-003

项目锁定 @tanstack/react-query 5.108.6。依据官方 [useQuery](https://tanstack.com/query/latest/docs/framework/react/reference/useQuery)、[取消](https://tanstack.com/query/latest/docs/framework/react/guides/query-cancellation)和[重试](https://tanstack.com/query/latest/docs/framework/react/guides/query-retries)。复用单一 QueryClient，表单草稿、选中项和提示计时留在组件。远端状态由 Query 管理，写请求用 Mutation。

## 键与身份

- [batchKey](../../frontend/src/features/ingestion/batch-queries.ts) 为 ['ingestion','batch',epoch,id]。同批观察者复用请求。保留 ['alerts'] 和 ['log-explorer'] 两个目录，筛选和分页必须进入相应查询键。
- [分析](../../frontend/src/features/analysis/AlertAnalysis.tsx)沿用 ['alert-analysis',alertId,'history',page] 和 detail/id。[知识库](../../frontend/src/features/knowledge/KnowledgeSearch.tsx)沿用 ['knowledge','index-job',jobId]。AI-003 沿用任务 ID 详情键。最新意图待调度时历史每 1.5 秒刷新，冷却时降至 15 秒，分析任务运行中每秒刷新，终态停止。策略更新和批次完成时重新检查相应历史。先复用取消、重试策略，保留各自业务状态。
- [query-client](../../frontend/src/app/query-client.ts) 在 auth/me 身份或角色变化时递增代次，删除非认证查询及 Mutation 缓存，重挂工作区。401 清会话，旧代回执不得写回。不得将认证和业务数据持久化到 localStorage。服务端每次复核权限，跨标签页变更依赖下次身份刷新或请求，内存缓存不能代替授权。

## 批次规则

1. 每次新提交捕获输入、生成新 UUID。网络结果未知时手动复用原闭包。编辑后点新导入使用新键。409 表示同键请求内容冲突。导入与管理员 retry 均不自动重发。无稳定外部 ID 的文本跨新请求可能重复。
2. 保存回执先取消旧读，再 setQueryData 写入回执和起点。staleTime 1 秒，失去观察者 180 秒后可回收。PENDING 每 2 秒、RUNNING 每秒，30 秒后每 5 秒，120 秒后保留已知状态并暂停。后台不持续轮询。挂载、聚焦、重连仅对未暂停且未终结的已有状态自动刷新，首次无数据时正常获取。手动读取重开时间窗，管理员重试成功以新回执恢复。
3. 透传 Query 的 signal 至 fetch，与 10 秒和剩余跟踪时长取较短者。主动取消不重试，网络失败、超时及 502/503/504 最多额外两次，间隔 500/1000ms。400/401/403/404/409 不自动重试，429 暂停，后续如有 Retry-After 契约再按其下限恢复。拒绝访问隐藏旧回执。GET 失败只说明状态未知。
4. 仅共享请求首次观察到成功转换时失效告警目录、日志查询和分析历史缓存，不在每个组件 effect 重复刷新，不触发 POST。管理员手动重试限 FAILED 且 canRetry，后端仍复核角色和队首。测试见 [batch.test.ts](../../frontend/tests/batch.test.ts) 和 [浏览器验收](QUALITY_STRATEGY.md)。
