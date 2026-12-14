# REV-003 学习笔记 · 一个任务什么时候可以安全重试

假设第三次检测已写完告警，此时服务收到停机请求。进程可能在提交之前退出，也可能提交后丢失响应。若看到异常就减一次尝试，可能让已提交的任务再次运行。判断依据是数据库确认的事务结果，以及当前 Worker 是否仍持有租约。

## 一、停机和隔离

[WorkerPool](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerPool.java) 实现 Graceful Shutdown。RUNNING 时每个固定消费者处理一条，STOP_ACCEPTING_WORK 阶段停止新调度，DRAINING 允许已开始的工作结束，超时才请求中断。STOPPED 表示调度器生命周期结束，驱动或外部调用可能仍未返回。Spring 在销毁依赖的数据源前先销毁消费者，使回滚和短事务恢复有机会完成。

Bulkhead Pattern 的做法是给检测、分析、向量索引独立线程池。原来一个慢分析可能占住唯一调度线程。现在即使分析正在等待，索引仍可领取。固定延迟使休息间隔从上一次工作结束开始计算。线程池里只登记固定数量的循环，业务积压保存在 PostgreSQL，重启后可重新领取。代价是多了线程和连接竞争，不能替代数据库容量规划。

## 二、锁、取消和失败

看 [DetectionQueue.complete / recover](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionQueue.java)、[Worker](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionWorker.java) 和 [release.sql](../../backend/src/main/resources/sql/detection/release.sql)。

| 时刻 | 持久化状态或动作 |
|---|---|
| 领取 | 短事务提交，attempt_count 由 2 变 3，持有 token A |
| 业务事务 | 先锁来源进度，再锁任务，写事件分类、告警、进度和结果 |
| 提交前被取消 | beforeCommit 检查中断，抛出 Cancelled，业务写入全部回滚。领取事务仍有效 |
| 回滚已确认 | 新事务只锁任务，复核 A、RUNNING、次数、未过期和未返还，延迟 3 秒，次数回到 2 |
| 持有者已变 | B 已重领或任务已完成，A 不能再释放、续租或完成。结果未知也不能退款 |

Cancellation 描述主动停止，Failure 描述本次业务未能完成。真实错误按第 1、2 次分别等 1、4 秒，第三次阻塞队首。停机和纯锁竞争各仅可恢复一次。管理员重试显式开始新周期，保留审计。进度更新与管理员重试只需 FOR NO KEY UPDATE，兼容外键 KEY SHARE。普通 GET 用一致只读快照防止授权检查和读取分裂。

[limits.sql](../../backend/src/main/resources/sql/detection/limits.sql) 把等锁、语句、事务内空闲分别限制在 2、8、10 秒。等锁时间会消耗 15 秒租约。单条语句成功并不能排除多条累计超时，因此还需 60 秒总期限和最终令牌校验。55P03 在此路径标记锁超时，57014 视为语句取消或超时，单凭后者无法推断停机意图。SET LOCAL 随事务消失，超时事务必须先回滚。

## 三、租约、时钟和水位

[AnalysisWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java) 在短事务领取后离开事务再做检索和模型调用。[LeasePulse](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/LeasePulse.java) 每 10 秒及阶段边界调用 [renew.sql](../../backend/src/main/resources/sql/analysis/renew.sql)。续期取当前真实时间加 30 秒和本次 120 秒上限的较早值。续租失败中止后续步骤。最后的 [complete.sql](../../backend/src/main/resources/sql/analysis/complete.sql) 仍要锁行并比较租约令牌和期限，这就是此处的 fencing。数据库只接受当前拥有者的结果，外部 API 未必认识这个令牌。请求已发出却丢失响应时，必须保留 UNKNOWN 预算等待核对。

业务事件时间、接收时间和租约时间是不同概念。若 2020 年收到标记为 2021 年的事件，今天比较 now() 会漏判。看 [V013](../../backend/src/main/resources/db/migration/V013__repair_historical_watermarks.sql) 如何对每条记录使用自身接收时间，再从合法计入项重建水位。恢复新检测并不能恢复全部历史统计。

### R-2 · 为什么先封顶再取最大值

假设同一来源的快钟事件在 00:00 收到，事件时间是 00:05。另一条在 00:06 收到，事件时间是 00:02。若分别取最大事件时间与最大接收时间再封顶，得到 00:05，错误地借用了另一条记录的接收时间。逐条取较早值，得到 00:00 和 00:02，正确水位是 00:02。

[DetectionPolicy.advance](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionPolicy.java) 对候选值取单调最大值。[V015](../../backend/src/main/resources/db/migration/V015__cap_detection_watermarks_at_ingestion.sql) 用相同算法过渡旧水位。规则窗口按原始事件时间划分，延迟执行时使用持久化的接收时间。实际测试取同源两批，接收时间均为 00:04:59，事件时间分别为 00:09:58 和 00:04:57。旧算法相差 301 秒，第二批会被拒。封顶后只差 2 秒，两批分别命中 00:05 与 00:00 窗口，水位保持 00:04:59。代价是不能靠快钟提前关闭统计窗口，ANO-001B 还需来源覆盖证明。

## 四、查询、写入和通知

[batch-queries.ts](../../frontend/src/features/ingestion/batch-queries.ts) 以查询键定位 Query Cache，共享同一次在途请求。staleTime 决定数据何时过期，gcTime 决定无人观察后何时回收。二者都不控制业务期限。稳定 started 让组件重渲染不会重启两分钟倒计时。PENDING 每两秒，RUNNING 每秒，30 秒后降到五秒。终态还要限制重挂、聚焦和重连。卸载传递 AbortSignal，断网或读取失败保留最后已知状态。

[useImport](../../frontend/src/features/ingestion/useImport.ts) 使用 Mutation 表达用户写入意图。[submission](../../frontend/src/features/ingestion/batch.ts) 闭包保留输入与键。接收后直接把回执放进缓存，后续读取失败只重试 GET。成功转换只刷新关联查询。换号清缓存并拒绝旧代回调。

未来 Dashboard 可以用 SSE 从服务端单向提示变更，浏览器通过 REST 核验。WebSocket 适合持续双向通信，需要自行管理更多连接状态。多实例可以通过 LISTEN/NOTIFY 提示各节点，监听者离线会漏掉消息。真正的任务保存在数据库，通知丢失时重新拉取。详见 [SSE 设计](../ARCHITECTURE.md)。

## 五、Repository 与 SQL 选型

[DetectionTaskRepository](../../backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionTaskRepository.java) 负责 SQL 与行映射，返回受影响行数。业务服务决定零行是租约丢失还是正常空闲。Repository Pattern 使 SQL 和流程各自易读，但不要让每个方法独立提交，否则无法整体回滚。

简单主键读取内联可同时看清参数与返回值。复杂 [head.sql](../../backend/src/main/resources/sql/detection/head.sql) 涉及队首顺序和两类锁，独立保存利于 EXPLAIN 与复核。原生 SQL 可精准表达 PostgreSQL 锁和向量能力，需手工维护映射。jOOQ 对动态组合和类型检查有益，但需引入生成流程。ORM 适合实体生命周期与常规 CRUD，关键队列仍需明确 SQL、锁和执行顺序。详见[规范](../engineering/DATA_ACCESS_GUIDELINES.md)。

## 测试、局限与动手练习

[复测命令](../engineering/QUALITY_STRATEGY.md)。64 项 JUnit、13 项 Bun、9 套集成、REV003_PASS、Cloudflare 本地替身和两种 Chrome 视口通过。正反顺序输入同一合法集合得到相同窗口和命中数。锁等待从原案例 20015 ms 丢租约改为约 2043 ms 受控回滚。对照是合成实验，不代表生产延迟。未做线上容量、真实付费请求或历史结果重放。

1. **Java / SQL**。在隔离库扩展 ReliabilityChecks，让同一任务连续两次遭遇锁竞争。第一轮验证原额度返还，第二轮在释放来源锁后执行恢复，断言额度未再次返还、退避和令牌正确。再用旧令牌尝试写入，证明进度未变。
2. **TanStack Query**。用两个 QueryObserver 订阅同一批次，模拟 RUNNING → 503 → SUCCEEDED。断言取消其中一个观察者不会取消另一位的请求，最后一个卸载才中止请求。再换账号，证明原回执不会出现。

## 面试自测

1. **为什么业务回滚后尝试次数仍增加？** 领取早已独立提交，业务回滚只能撤销后一个事务。
2. **为什么不能遇到异常就退还次数？** 提交响应可能丢失。需要确认回滚、验证当前令牌并限制返还次数。
3. **为什么等锁后不用 now() 判断租约？** 它停留在事务起点，clock_timestamp() 才能反映真实等待时间。
4. **续租成功是否足够？** 续租后仍可能停顿和被重领，最终写入必须再次核验。
5. **线程隔离能消除所有互相阻塞吗？** 数据库连接、CPU 和外部配额仍共享，要监控排队及连接等待。
6. **为什么同批内不逐条推进水位？** 后来的时间戳若先处理，会误拒同批早到窗口，导致输入顺序改变告警。
7. **为什么状态读取失败不能重新导入？** 导入可能已提交，无外部 ID 的文本用新键提交会重复入库。
8. **为什么 refetchInterval=false 还可能发请求？** 重新挂载、聚焦、恢复网络和手动失效有独立触发条件。
9. **SSE 掉线后如何补数据？** 重新认证、检查权限，通过 REST 读取真实状态。普通 NOTIFY 没有持久化重放。
10. **为什么复杂 SQL 单独存？** 便于核对锁、查询计划和更新条件，同时保留服务层事务边界。

建议提交信息 `refactor(core): harden worker reliability and standardize query and repository boundaries`。
