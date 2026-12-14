# LOG-003A · 从导入回执到有序检测

2026-12-14，dev@df88b17。跟踪 FR-LOG-02/05、FR-DET-02/04/05、DR-02/03、NFR-REL-01、AT-02/03/10。机器采集的 FR-LOG-08 只交付服务端基础。

## 1. Producer–Consumer 与请求幂等

从 [DemoIngestionService](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 的 importEvents 开始。用户会话与 CSRF 校验后，控制器解析 SSH JSON、SSH 文本或 Nginx 文本。接收事务复核用户启用状态、权限版本与角色，取得来源锁。首次导入会登记演示来源。当前单组织沿用原有 ADMIN、ANALYST 可导入的来源范围，未提供机器身份或来源 ACL。

生产者同事务写入批次、事件、检测任务。接收后 HTTP 200 表示已取得持久回执。此时后台可能还没生成告警。这个短暂差异就是最终一致性。客户端可以马上展示接收统计，同时按 batchId 跟踪检测。

[ImportRequest](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/ImportRequest.java) 校验可选的标准 UUID 字符串，对按固定顺序编码的 JSON 数组做 SHA-256。SSH JSON 取校验后的事件 DTO 列表，保留事件顺序。SSH 文本取年份、时区和解码文本，Nginx 取解码文本。空白行和换行风格也进入文本摘要。摘要包含无法解析的行，避免只比较入库成功的子集。作用域由操作者、路由和来源单独限定。改变序列化规则应考虑旧键兼容。

- 同键同摘要直接返回原批次和当前状态。同键改内容返回 409。未分配新序号。
- 不同键仍按来源和外部事件 ID 去重。同批同 ID 内容冲突时整组拒绝，避免第一行决定结果。无 ID 的重复行照常计入。
- 空请求 400。非空全拒绝或全重复批次照常排队，完成后只推进序号。事务失败同时撤回序号分配。数据库故障 503 时应保留原键。

## 2. PostgreSQL 领取、锁与有界执行器

[head.sql](../../backend/src/main/resources/sql/detection/head.sql) 中的两个条件分别解决顺序与竞争。

```sql
WHERE NOT s.blocked AND t.batch_seq=s.last_completed_seq+1
  AND ((t.status='PENDING' AND t.attempt_count<3 AND t.available_at<=statement_timestamp())
    OR (t.status='RUNNING' AND t.lease_until<=statement_timestamp()))
ORDER BY t.available_at,t.id
LIMIT 1 FOR NO KEY UPDATE OF s SKIP LOCKED FOR UPDATE OF t SKIP LOCKED
```

假设 A1 已在处理，A2 即使可执行时间更早，也不满足来源进度条件。B1 可以被另一消费者领取。SKIP LOCKED 遇到已锁行继续查找，其本身不保证来源顺序。候选行与领取更新在同一短事务，提交后行锁释放，后续由租约代表执行权。

默认 PostgreSQL READ COMMITTED 下，两次查询间可能有其他事务提交。接收先锁用户和来源，再分配来源进度。来源行用 FOR NO KEY UPDATE，与外键校验所需的 KEY SHARE 兼容，避免接收等进度、完成等来源的循环。消费和重试按进度、任务次序锁定。告警详情与分析窗口沿用 REPEATABLE READ，避免同次读取中计数和证据跨快照。

[DetectionWorker](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionWorker.java) 在 Web 应用就绪后只注册两个固定延迟循环，间隔 250 ms，启动错开 125 ms。每个循环空闲才取一条并在本线程完成。最多两个执行中的任务，没有按请求排队的内存积压。数据库连接按事务借还，两个消费者最多同时占用两条业务连接，仍需为 API、Session、索引和分析留余量。停机中断并最多等待 10 秒，未完成任务依赖过期恢复。实例数增加会叠加轮询压力。

单体当前已有 PostgreSQL，接收和入队可以一次提交。引入 Kafka 还需协调数据库提交与消息发布、分区顺序、消费进度及运维。当前取舍是承担数据库轮询和热点来源排队，依据 PERF-001 再决定是否引入中间件。

## 3. Lease、失败与恢复

[DetectionQueue](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionQueue.java) 的 claim、complete、fail 分属独立事务。领取生成 UUID，尝试次数加一。租约初始 15 秒，进入完成事务以及每 16 个受影响窗口检查并续期，最远到本次 started_at 后 60 秒。续约使用数据库 clock_timestamp()，避免 now() 在长事务中固定为事务起始时刻。完成期间持有行锁，续约随事务提交或回滚。单步执行超过租期会丢失执行权，不会无限续约。

先锁进度和任务并复核批次、序号、版本、尝试与租约，再写业务。最后的 [complete.sql](../../backend/src/main/resources/sql/detection/complete.sql) 仍要求 status 为 RUNNING、lease_id 匹配且未到期。影响零行时记录 LEASE_LOST 和进程内计数，并抛出运行时异常，撤回所有业务写入。旧消费者也不能提交失败结果。检测允许重新执行，效果通过事务和唯一键保持幂等。

业务异常在前两次分别延迟 1 秒、4 秒回到 PENDING。进程退出则到期换新租约。第三次失败或第三次租约到期后进入 FAILED，来源 blocked。其他来源不受影响。[管理员重试](../../backend/src/main/resources/sql/detection/retry.sql) 在原任务保留批次与 fixed-v1，记录操作者和原因，开启新的三次周期。当前记录每周期的次数和终态、管理员重试审计及受控运行日志，未单独归档每次尝试。

## 4. Event Time、Watermark 与证据

[DetectionPolicy](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionPolicy.java) 先检查未来时间，再对比批前水位。若批前水位为 10:05:01，10:00:00 迟到，10:00:01 仍允许。若接收时间为 10:01，10:06 可计入，10:06:01 标记未来。首批没有迟到下界。始终用同一个旧水位判定整批，按后续 REV-003 R-2 的决定，最后取旧水位和所有 COUNTED 事件各自 min(eventTime, ingestedAt) 的最大值。没有有效事件时水位保持不变。

合格的迟到记录可能修订前一 UTC 窗口。规则只重算受影响的规则、IP 和半开时间窗。[窗口条件](../../backend/src/main/resources/sql/event/in-rule-window.sql) 同时约束阈值、证据、统计和分析抽样。日志列表仍显示所有状态。历史分析保留当时的快照。来源水位仅提供迟到判定基准，无法证明中间没有断采。ANO-001B 还需要独立覆盖证明。

## 5. 前端和 Transactional Outbox

[batch.ts](../../frontend/src/features/ingestion/batch.ts) 用闭包保存本次输入和 UUID。新导入生成新键，网络重试复用同一闭包。[BatchStatus](../../frontend/src/features/ingestion/BatchStatus.tsx) 每秒 GET，最多 60 次，单次查询限 10 秒。终态、读取失败、卸载均停。重新读取只查询，成功后刷新告警和日志。离开后可在批次查询输入原 ID。失败检测只有管理员可重试。

[告警 upsert](../../backend/src/main/resources/sql/alert/threshold-and-conflict.sql) 返回稳定告警 ID 和新旧计数。旧计数为空表示新建。AI-003 可在同一完成事务写 Outbox，以告警 ID、触发类型和策略版本等构成唯一意图键。首次达到阈值时只生成一次意图，持续增加计数不能重复触发。独立消费者提交后再处理，避免推理占用锁和连接。本次未创建 Outbox 或调用真实模型。

## 验证与局限

- `python3 backend/scripts/check-toolchain.py` 通过。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 通过 57 项，零跳过。[单元测试](../../backend/src/test/java/com/aisecurityloganalyzer/detection/application/DetectionPolicyTest.java) 检查请求、边界、单调性和退避。
- `python3 backend/scripts/check-core.py` 通过九套及 Cloudflare 本地替身专项。[HTTP 驱动](../../backend/scripts/check-detection.py) 结合 [JVM 驱动](../../backend/src/test/java/com/aisecurityloganalyzer/detection/repository/DetectionChecks.java)，分别测试多进程重复提交、两个 JVM 争抢、两来源并发、最后写入零行的整体回滚、恢复、阻塞、审计和权限。通过控制测试库时间字段构造边界。V009 → V011 后填入合成数据，再升级 V012 并经 API 读取旧分析和 5 条证据。
- PostgreSQL 19.0 本地 EXPLAIN ANALYZE 单次观察，空队列索引探测 0.046 ms。加入 20,000 条背景事件后，选择性窗口通过 security_event_rule_lookup_idx 读取 6 条，0.043 ms。这些是单次 SQL 执行时间，不能推算生产吞吐或 P99。
- frontend 下 `bun test` 9 项和 `bun run build` 通过。主包有体积警告。未做浏览器端到端、远端 CI、压测或独立评审。

## 独立练习

在隔离库为 A、B 各建两个批次。用两个 SQL 会话使 A1 的锁保持未提交，验证另一个会话只能领取 B1。随后回滚 A1，尝试把 A2 的 available_at 提前，写出阻止 A2 越过 A1 的断言。

## 面试自测

1. 为什么仅用 SKIP LOCKED 无法保证同来源有序？
2. 请求摘要、外部 ID 和采集偏移各能防止哪种重复？
3. 为什么领取成功后还需要租约和末次条件写入？
4. 在事务中用 now() 判断租约会出现什么误差？
5. 为什么要冻结批前水位？如何处理跨窗口的合格迟到事件？
6. 如果计算变慢，如何从来源积压和连接池指标判断能否增加消费者？
7. 如何确保告警写入和未来自动分析意图共同提交？

建议提交信息为 `feat(detection): add transactional ingestion and ordered PostgreSQL detection queue`。
