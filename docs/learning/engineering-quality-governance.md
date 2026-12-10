# 工程质量治理与 AI 协作

测试应从可观察的行为出发。[DemoIngestionService](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 在来源行锁下插入新事件并更新告警。单测可以直接检查规则窗口。真实 PostgreSQL 集成测试用同源并发、重放和事务回滚验证这个边界，因为 Mock Repository 无法复现锁和约束。[分析任务领取 SQL](../../backend/src/main/resources/sql/analysis/claim.sql) 使用租约与 SKIP LOCKED，可以从谁领取、谁能提交和过期如何恢复三方面审查。

在 backend 执行 `./mvnw test`，从 target/surefire-reports 查看哪些测试实际运行。在 frontend 执行 `bun run build` 检查类型与打包。再阅读 [HTTP 认证回归](../../backend/scripts/check-auth.py) 的失败断言。练习为任务提出一个负例，明确预期状态码和数据库变化，说明 AI 生成的测试若只断言成功会漏掉什么。实际测试应使用独立 PostgreSQL 测试库。

覆盖率表示执行了哪些行或分支。CI 把已稳定的命令和证据固定下来。运行时用 Request ID/Trace ID 串起处理过程，用有界状态和低基数指标观察趋势。性能比较先固定合成数据、负载和环境，保留故障前后两组观测。可在面试中描述实际事务保证、可复核的失败案例及尚未测量的边界。[质量策略](../engineering/QUALITY_STRATEGY.md)

复习题

1. 行覆盖率上升后，为什么仍要验证半开时间窗、数据库锁和注销后的权限？
2. 如何区分 PostgreSQL 响应慢、连接池排队、模型限流和异步工作器积压？
3. AI 生成代码和测试都通过时，怎样设计一条独立证据来验证边界？
