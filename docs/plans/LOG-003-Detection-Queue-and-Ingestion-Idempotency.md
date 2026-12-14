# LOG-003 · 检测队列、迟到策略与接收幂等

- 状态：负责人已批准（2026-12-11）。LOG-003A 已获 Claude APPROVE WITH COMMENTS。后续修复见 [REV-003](REV-003-Reliability-Hardening.md)，待复审和负责人验收。LOG-003B TODO。
- 来源：ONBOARD-CLAUDE-001 审查发现 F2（无 ID 日志重放重复计数）与 F3（[ADR-003](../adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md) 未实现）。
- 基线：`dev` 的 `b795c1a`。
- 负责人决定（2026-12-11）：在 LOG-003 实现 ADR-003 的检测队列，相关文档直接在 `dev` 修改。
- 追踪：FR-LOG-02/05/08、FR-DET-02/04/05、DR-02/03、NFR-REL-01、AT-02/03/10。

## 2026-12-14 · LOG-003A 交付

基于 dev@df88b17。Stage A 新增 V012、批次与幂等接收。Stage B 完成双消费者、租约、延迟重试、阻塞恢复、水位与计数。Stage C 调整三种回执、批次查询、日志状态、管理员重试和默认回归。源端机器凭据、稳定位置列和覆盖证明归 LOG-003B。核验入口和边界见[学习笔记](../learning/log-003a-detection-queue.md)。

## 2026-12-14 · REV-003 补充

V013 仅修正受污染水位，V014 增加有界恢复。按 ADR-003 统一来源状态锁，GET 使用只读一致快照。批次跟踪改为 TanStack Query。AI-003 仍在完成事务内接入 Outbox。LOG-003B 优先稳定的主机来源标识，事件批量集合更新留待性能验证。未更改 5 分钟容差。

## 实施前现状（历史基线）

- [`DemoIngestionService.importEvents()`](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 在一个事务内锁定来源、写事件，并同步重算告警窗口。仓库内没有批次表、检测任务、来源水位和迟到截止线。
- 告警唯一键为 `(source_id, source_ip, rule_code, window_start)`，不含规则版本。窗口计数对窗口内的全部事件执行 `count(*)`，见 [`event/in-rule-window.sql`](../../backend/src/main/resources/sql/event/in-rule-window.sql)。
- `security_event` 只按 `(source_id, external_event_id)` 去重。Nginx 与 SSH 文本解析器传入 `NULL`。PostgreSQL 把 NULL 视为互不相同，所以同一批文本重放会全部重新入库并重复计数。

## D1 · 检测队列（实施 ADR-003）

1. **接收事务。** 锁定来源后，分配同来源连续批次序号，写入批次记录（请求键、请求摘要、received/accepted/rejected/duplicate、状态）。事件关联批次后入库，同时写一条该批次的检测任务和规则快照版本，然后提交。接收事务不再计算告警。
2. **领取。** 工作器只领取每个来源的队首任务，即序号等于“已完成序号 + 1”的任务。使用短事务、`FOR UPDATE SKIP LOCKED` 和租约。不同来源可以并行。
3. **租约。** 执行中续约，完成写入必须匹配 `lease_id` 且租约未过期。写入返回 0 行时记录告警日志与计数，不能静默忽略（吸取 F1）。
4. **完成事务。** 锁定来源检测状态并核对租约。以**批次开始前**的水位判定迟到：`eventTime < watermark − 5 分钟` 标为 `TOO_LATE`，等于边界仍计入。超过未来容差（5 分钟，相对 `ingestedAt`）标为 `FUTURE_EVENT_TIME`。对计入的事件 upsert 窗口告警，再用所有计入事件各自 min(eventTime, ingestedAt) 的最大值单调推进水位（REV-003 R-2，V015），最后标记任务成功。这些写入在同一事务提交。
5. **计数口径。** 窗口计数和证据查询只统计 `COUNTED` 事件。迁移时把既有事件回填为 `COUNTED`，并把既有来源的水位回填为 `max(event_time)`。
6. **失败。** 可重试错误按退避回到 `PENDING`，最多 3 次。终态失败阻塞该来源的后续检测，其他来源不受影响。ADMIN 可以对同一任务发起受审计的重试，输入和规则快照不变。
7. **规则版本。** FR-DET-01 的可配置规则尚未实现。本切片保留 `rule_code` 唯一键，任务只记录规则快照版本字符串。规则可配置时再迁移告警唯一键。
8. **调度。** 检测工作器使用独立、有界的执行器，避免与分析、索引工作器共用一个默认调度线程。

### 对下游切片的接口

- **AI-003。** 告警新建或跨越阈值时，在**同一事务**内写分析意图（Transactional Outbox）。挂钩点放在调用 `DetectionRepository.upsert` 的事务里。即使 AI-003 先于检测队列落地，迁到完成事务后挂钩位置也不变。
- **ANO-001B。** 统计窗口只读 `COUNTED` 事件，并以来源水位判断窗口是否封闭。迟到重算由检测完成事务触发窗口修订。

## D2 · 接收幂等（F2）

| 输入 | 去重依据 | 说明 |
| --- | --- | --- |
| 带外部事件 ID（SSH JSON、标准 JSON） | `(source_id, external_event_id)` | 保持现状 |
| 任意导入请求 | `Idempotency-Key`（UUID），作用域为主体 + 路由 + 来源 | 同键同摘要返回原批次结果，同键异摘要返回 `409`。前端每次提交生成一个键，重试时复用（与分析请求同模式） |
| 采集器读取的文件或流 | 稳定位置键：流标识 + 行起始字节偏移 | 唯一约束为 `(source_id, stream_key, stream_offset)`。建议新增列并加部分唯一索引，不复用 `external_event_id` |
| 无键、无 ID 的手工重复粘贴 | 不去重 | 符合 FR-LOG-05 的“无 ID 合法重复事件不被无条件去重”。UI 需要提示 |

**不采用内容哈希。** 攻击洪泛中，同一秒、同一 IP、同一路径的重复行都是合法事件。按内容去重会低估计数，违反 FR-LOG-05。这一条修正了审查报告中 F2 的初始建议。

## 数据库候选（迁移编号待协调）

- `ingest_batch`：来源、序号、主体、请求键、请求摘要、四项统计、状态。唯一约束为 `(source_id, batch_seq)` 和请求键的作用域。
- `detection_task`：批次、规则快照版本、状态、尝试次数、租约、错误码。
- `source_detection_state`：来源、水位、已完成序号、阻塞状态。
- `security_event` 新增列：`batch_id`、`detection_status`（`PENDING`、`COUNTED`、`TOO_LATE`、`FUTURE_EVENT_TIME`），可选新增 `stream_key`、`stream_offset`。
- 未修改 V001–V011。空库应用全部迁移，升级测试按 V009 → V011 → V012 执行，V011 填入合成事件、告警和分析。

## 拆分（2026-12-11 负责人批准）

| 切片 | 范围 | 建议次序 |
| --- | --- | --- |
| LOG-003A · 服务端 | 批次、`Idempotency-Key`、检测队列、水位与迟到、计数口径、导入 API 契约 | 在 AI-003 与 ANO-001B 之前完成 |
| LOG-003B · 采集 | 来源机器凭据（FR-AUTH-03）、HTTP 批接收、检查点、覆盖状态、背压、稳定位置键 | 保持原 12-19 位置 |

理由：两部分合计无法在一天内完成。LOG-003A 决定告警的产生方式，AI-003 和 ANO-001B 都依赖它。

## 验收用例

- 同一批事件以不同输入顺序导入，告警结果相同。
- 迟到边界：`watermark − 5 分钟` 计入，早 1 秒标 `TOO_LATE`。未来容差两侧各有一个用例。
- 相同 `Idempotency-Key` 重放：返回原批次，新增 0 条，告警计数不变。同键异内容返回 `409`。
- 工作器在执行中退出：租约到期后恢复，结果不重复计数。旧工作器的完成写入被拒绝且有日志。
- 来源队首终态失败只阻塞该来源，其他来源继续检测。ADMIN 重试成功后队列继续推进。
- 同一来源的并发批次按序号串行检测。
- 迁移：空库可以应用全部迁移；含告警和证据的 V009 库升级后，回填正确，原告警计数不变。

## 原计划风险

- 导入响应从同步告警数改为批次与检测状态（负责人已批准），前端和 9 个 `check-*.py` 脚本需要随 LOG-003A 同步更新。
- 告警出现会延迟一个调度周期，前端需要轮询或刷新。
- 按来源串行检测可能造成队首阻塞，需要纳入监控（OBS-001）。

## 负责人决定（2026-12-11）

- 采用 LOG-003A/B 拆分，LOG-003A 在 AI-003、ANO-001B 之前完成。
- 导入 API 改为返回批次与检测状态。
- 允许迟到 5 分钟，未来时间容差 5 分钟。
- 稳定位置键采用新增列方案。
