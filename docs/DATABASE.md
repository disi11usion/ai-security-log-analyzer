# 数据库设计

## AI-004 · V018 云端调用

[V018](../backend/src/main/resources/db/migration/V018__cloud_analysis.sql) 给策略修订增加模型选择和授权人账号版本，旧修订默认 MOCK。新增 analysis_cloud_call，每个分析任务每个用途最多一行。预留时按 UTC 日统计不同分析 ID，按 UTC 日/月累加保守估值。超时和未知用量不释放，不存密钥、原始请求或响应。升级前停止旧工作进程并备份。升级本身不会启用云端或重放历史告警。

当前本地演示通过 [V001](../backend/src/main/resources/db/migration/V001__local_log_demo.sql) 创建三张业务表，通过 [V002](../backend/src/main/resources/db/migration/V002__enable_pgvector.sql) 启用 `vector` 扩展。先用 Flyway 支持实际交付的功能，后续按功能增加迁移。[INIT-005 原始设计及 SQL](archive/init-005/DATABASE.md) 保留为参考。

| 表 | 用途 |
|---|---|
| `log_source` | 来源键唯一。首次导入时登记来源 |
| `security_event` | 记录事件时间、接收时间、事件类型、源 IP 和可选外部事件 ID。同一来源下外部事件 ID 唯一 |
| `security_alert` | 同一规则、来源、源 IP 和窗口起点唯一，保存当前窗口命中数 |

小批量导入和规则计数在同一事务执行。导入以来源行锁串行化同源请求，两个同时到达的小批次不会各自错过阈值。UTC 窗口按实际入库的事件时间计算。证据与计数使用相同规则谓词，分页参数默认为 100 条、最多 200 条。告警列表仍返回最近 100 条。无外部事件 ID 的重复输入分别计数。

初版用确定性 SSH 规则接收合成 JSON。更多解析器、告警调查及留存会随功能逐步补齐。向量字段和索引随知识库功能引入。若实验库曾应用原始草案 SQL，使用独立空库验证当前迁移。


## 日志查询索引

[V003](../backend/src/main/resources/db/migration/V003__index_events_for_log_explorer.sql) 为日志列表增加 `(event_time DESC, id DESC)` 索引。原有检测索引 `(source_id, event_type, source_ip, event_time, id)` 保留给窄范围组合查询。使用本机 PostgreSQL 19.0、32 个来源和 60,000 条合成事件，在相同数据上执行 `EXPLAIN (ANALYZE, BUFFERS)`。默认页为 `LIMIT 51 OFFSET 0`，包含一条用来判断 `hasNext` 的记录。

| 查询路径 | V003 前 | V003 后 |
|---|---|---|
| 默认首页 | 全表扫描 60,000 条，Top-N 排序，19.298 ms | 时间与 ID 索引读取 51 条，无 Sort，0.059 ms |
| 仅时间范围 | 全表扫描后保留 54,000 条，Top-N 排序，16.138 ms | 时间与 ID 索引读取 51 条，无 Sort，0.069 ms |
| 来源 + IP + 类型 + 时间 | 检测索引定位 13 条，再排序，0.071 ms | 仍使用检测索引，0.071 ms |
| 仅来源首页 | 来源前缀索引定位后做 Top-N 排序，1.132 ms | 时间索引顺序扫描并按来源过滤，0.329 ms |

以上为本次样本结果。深页和高度偏斜的来源分布会产生不同执行计划。


## 用户、角色与 JDBC 会话

[V004](../backend/src/main/resources/db/migration/V004__user_accounts_and_sessions.sql) 追加身份及会话表。Spring Session 的建表初始化关闭，由 Flyway 管理同一套结构。

| 表 | 关键约束及用途 |
|---|---|
| `app_user` | UUID 主键、唯一用户名、BCrypt 哈希、启用状态和权限版本 |
| `app_role` | 初始化 ADMIN 和 ANALYST 两种角色，角色代码唯一 |
| `app_user_role` | 用户与角色外键，复合主键防重复授权 |
| `spring_session` | 会话 ID 唯一，过期时间和主体名称各有索引，便于清理和查询 |
| `spring_session_attributes` | 按会话主键和属性名存储 Spring Security 上下文、CSRF Token 等属性。删除会话级联删除属性 |

角色关系变更、账号启用状态变化或哈希变化时，同一数据库事务内递增 `auth_version`。认证后的每次请求按用户主键检查启用状态和版本。会话保留的是登录时的版本，旧版本在下一次请求时销毁。初始化管理员在同一事务中新增用户并授予 ADMIN，唯一用户名约束用于保证重复初始化不会改写已有账号。原有日志表和索引保持原契约。


## HTTP 事件与规则查询

[V005](../backend/src/main/resources/db/migration/V005__http_event_attributes.sql) 在 `security_event` 追加 `http_method`、`request_path` 和 `http_status`。CHECK 约束要求 HTTP_REQUEST 三列完整且状态码在 100–599，其他事件使用 NULL。SSH 历史数据与外部事件 ID 约束沿用原结构。一个 HTTP 事件只占用一行，证据由规则窗口动态关联。

告警计数与证据查询先按 `(source_id, event_type, source_ip)` 缩小范围，再按 `event_time` 找到 UTC 半开窗口的记录。4xx 查询额外过滤状态码 400–499。分页使用 `ORDER BY event_time, id`，与既有检测索引顺序一致。

以本机 PostgreSQL 19.0、12 个来源和 60,000 条合成 HTTP 事件执行 `EXPLAIN (ANALYZE, BUFFERS)`：

| 查询 | 扫描方式 | 本次执行时间 |
|---|---|---:|
| HTTP 请求频率计数 | `security_event_rule_lookup_idx` 的 Index Only Scan，240 行 | 0.039 ms |
| HTTP 4xx 证据首页 | 同一索引顺序扫描并过滤状态，返回 100 行，过滤 298 行，无 Sort | 0.198 ms |
| Log Explorer 方法 + 状态 + 路径首页 | `security_event_time_id_idx` 倒序扫描，返回 51 行，过滤 2,071 行，无 Sort | 0.341 ms |

样本计划支持沿用现有索引。更深的 OFFSET、分布偏斜或更大的数据量需要重新测量。


## 知识文档、版本和分块

[V006](../backend/src/main/resources/db/migration/V006__knowledge_documents_and_chunks.sql) 新增以下三表。UUID 用于对外标识，原有 V001–V005 继续应用。

| 表 | 关系与约束 |
|---|---|
| `knowledge_document` | 文档标题、来源、许可、可见性及生命周期。外键指向创建账号。常规列表和共享有效列表各有稳定排序索引 |
| `knowledge_version` | 文档的一对多历史版本。每个文档内版本号、SHA-256 唯一，保存规范化文本、类型及分块数。数据库生成码点数量 |
| `knowledge_chunk` | 版本的一对多稳定分块，`(version_id, chunk_index)` 唯一，保存标题路径、策略、策略版本和原文定位。约束验证块长度与区间长度一致 |

定位单位为规范化原文的 Unicode 码点，从 0 开始，`[source_start, source_end)` 包含起点、排除终点。所有块文本均可由指定版本按区间重建。规范化只处理 BOM 和换行，不折叠空白、列表或代码片段。

创建、上传新版本和生命周期变更使用同一文档事务边界。新版本及状态变更按文档行锁串行化。新版本、撤回和删除递增 `publication_revision`。V007 复用发布修订和稳定的 chunk UUID。

## KB-002 向量空间、构建与发布

[V007](../backend/src/main/resources/db/migration/V007__knowledge_vector_indexes.sql) 使用 V002 启用的 pgvector，新增五张表。

| 表 | 关系与约束 |
|---|---|
| `embedding_space` | 供应商、模型、模型修订、维度、余弦距离、预处理版本共同定义空间。迁移初始化 256 维 Mock 空间 |
| `knowledge_catalog` | 单行保存活动空间指针 |
| `knowledge_index` | 任务及构建结果，同一文档、版本、空间与发布修订唯一。保存来源、语料类别、租约和尝试次数 |
| `knowledge_chunk_embedding` | 每个构建与分块最多一个向量。复合外键校验构建维度与块的版本归属。保存输入哈希，检查维度与向量范数 |
| `knowledge_publication` | 每个空间中每篇文档最多指向一个已发布索引。复合外键约束构建、文档与空间的一致性 |

待执行任务使用部分索引和 `FOR UPDATE SKIP LOCKED` 认领。每次认领生成 60 秒租约，每批成功写入时续约。超过最大尝试次数进入失败状态。部分失败的构建可重用仍有效的已保存批次。最终发布事务校验当前文档修订及向量数量，再更新发布指针。上传新版本后旧发布可继续服务，撤回或删除的文档在查询时立即排除。搜索只在活动空间做精确余弦排序，本阶段没有 HNSW 或 IVFFlat。[独立 SQL](../backend/src/main/resources/sql/knowledge-index/)

## AI-001 告警证据快照与分析任务

[V008](../backend/src/main/resources/db/migration/V008__mock_alert_analysis.sql) 新增 `alert_analysis`，用外键关联告警和请求账号。每个告警、操作者与请求键只产生一个分析 ID。历史采用 `created_at DESC, id DESC`，专用索引支持分页。快照、结构化结果和版本化引用以 JSONB 保存，状态、失败原因、租约、指纹及版本单独列出供受控查询。内容指纹为提交时规范序列化的 SHA-256，用于比较证据快照。

任务从 `PENDING` 进入 `RUNNING`，最终写 `SUCCEEDED`、`FAILED` 或 `SKIPPED`。使用 `FOR UPDATE SKIP LOCKED` 和 60 秒租约，过期任务最多被领取三次。终态 UPDATE 必须匹配当前租约，避免过期工作器覆盖结果。快照在后续导入中保持不变。历史引用重新检查原索引中关联的共享分块，失效只影响对外读取。真实出站用量及账本留到后续切片。

## QA-001 全文索引及证据快照 v2

[V009](../backend/src/main/resources/db/migration/V009__knowledge_full_text.sql) 扩展 knowledge_chunk，增加加权 tsvector 与 GIN。回填既有内容。关系、可见性、活动空间和发布资格继续在绑定后的查询中强制执行。V006～V008 保留。

报告的 JSONB 增加 v2 统计、采样版本、实际候选引用区间、截断记录和结构化结论。旧结果保留旧字段并可读取。查历史通过原构建和块关联复核长期共享资格；生成新上下文则加活动空间和当前发布检查。

## AI-002C 本机替身账本

[V010](../backend/src/main/resources/db/migration/V010__fixture_usage_ledger.sql) 增加 `fixture_usage`，每个 HTTP 尝试绑定 UUID、用途、模型、计量版本、创建时间、预留字节数、实际字节数、状态和结果码。UTC 账期按创建时间计算。实际量为空时按最坏预留占用额度。仅用于本机替身，不保存请求、响应、凭据或真实价格。

## AI-002D · Workers AI

[V011](../backend/src/main/resources/db/migration/V011__cloudflare_usage.sql) 新增 cloudflare / @cf/baai/bge-m3 / unpinned / 1024 / COSINE / synthetic-raw-v1。unpinned 表示没有可验证的供应商固定修订。保留原活动指针和旧索引。真实发布需另行验证修订和重建规则。

- `cloudflare_usage` 每个 attempt 一行。审批 ID 和场景唯一。记录模型、Prompt、用途、计价版本、输入估算、输出预留、报告 Token、推理明细、预留及估算和确认 Neurons、估算等值 USD、时间和结果。无正文。状态由 RESERVED 进入 SENDING，再转 SETTLED 或 UNKNOWN。明确未发送时可从 RESERVED 转 RELEASED。
- 在同一数据库下按 PostgreSQL 事务锁 1002004 串行预留。账期取 created_at 的 UTC 日、月，最近一分钟从全表独立取值。在途未完成超过 45 秒暂停新尝试。UNKNOWN 或超额未复核时全局暂停。3036 当日持续拒绝。SETTLED 表示收到可解析 Token，业务结果另记。confirmed_neurons 预留给可信平台值，当前兼容接口没有已验证的直接确认字段。
- `cloudflare_reconciliation` 每次尝试最多一条复核。运营人员须先确认请求已停止、取得平台凭证，关联独立 evidence_id 和确切用量，由受控数据库角色记录。无证据继续冻结。触发器禁止对进行中的新请求记账。复核凭证优先于直接确认值，两者都没有时按预留与估算的较大值占用。保留原始记录。尚无对账 UI、专用角色部署或供应商账单自动拉取。
- BGE-M3 的 `usage` 缺失或为 null 时，账本先记 `UNKNOWN / EMBEDDING_USAGE_MISSING` 并保留预留，再按完整向量校验写入 `business_outcome`。校验通过也要暂停核账。错误模型、损坏回执及 Chat 缺失用量继续按 INVALID_RECEIPT 处理。原始 `requires_review` 不回写，当前是否待复核以关联复核表后的 `pending_review` 为准。参阅[首轮复核证据](evaluation/ai-002d-stage-b.md)。

只读核查示例

```sql
SELECT u.attempt_id, u.scenario, u.state, u.outcome, u.business_outcome,
       u.actual_input_tokens, u.actual_output_tokens, u.reasoning_tokens,
       u.reserved_neurons, u.estimated_actual_neurons, u.estimated_usd,
       coalesce(r.confirmed_neurons, u.confirmed_neurons) AS verified_neurons,
       u.requires_review AND r.attempt_id IS NULL AS pending_review
FROM cloudflare_usage u LEFT JOIN cloudflare_reconciliation r USING (attempt_id)
ORDER BY u.created_at DESC LIMIT 10;
```

## REV-001 规划数据模型

当前物理基线是 V001–V011。此节只定义候选实体及约束。表名、字段和迁移顺序由各切片核定。未实现的结构不作为现有查询或部署依赖。

| 切片 | 规划实体与关系 | 约束及历史 |
|---|---|---|
| AI-002C | 扩展既有分析记录，增加真实模型调用尝试和用量账本 | 记录触发主体、告警/证据指纹、上下文引用、模型和 Prompt 版本、结构化结果及失败原因。保留调用用途、计量、未知及结算状态，使用 ADR-004 的短事务原子预算预留 |
| AI-003 | 关联组与成员、策略修订、分析意图、持久化任务与租约 | 源信号按组和成员身份唯一。等价自动任务使用组、证据修订指纹和分析配置版本去重。人工重分析单独关联历史。策略及证据快照只追加或带版本修订，按任务尝试号防止旧工作器覆盖 |
| ANO-001 | 覆盖状态、指标窗口及修订、基线快照、统计结果及日志证据 | 建议键为来源、指标、起点、长度、策略版本，加独立快照/修订。保留分子、分母、完整性和缺失原因，基线记录采样截至与合格历史范围。每个结果保存来源、指标、窗口、观测、样本数、均值、样本标准差、可空 Z-Score、阈值、基线和算法版本及证据引用 |
| LOG-003 | 来源凭据、采集批次、检测任务、来源检测水位、覆盖水位与可靠检查点 | 使用来源与稳定事件 ID、请求键或稳定文件位置去重，不按内容哈希去重，接收提交与回执对账。检测按来源队首串行，窗口只统计计入事件。[契约草案](plans/LOG-003-Detection-Queue-and-Ingestion-Idempotency.md)。检查点可恢复且可核验，文件轮转或读取中断可标记覆盖缺失 |
| ALT-001 / REP-001 | 调查状态修订、处理历史、报告快照 | 人工状态独立于规则严重度、Z-Score 与 AI 风险。报告引用分析和证据版本，缺失或已撤回数据用允许的摘要或失效标记 |

ANO-001B 先以合成覆盖标记验证完整、零事件和缺失窗口。LOG-003 实现采集覆盖证明后才用于实际采集来源；Cloudflare 采样数据与手动导入数据不作为完整窗口证明。统计读取只采用当前窗之前、计算时可用的合格历史修订。后来的数据修订产生新记录，原基线证据及已经生成的分析不被静默替换。冷启动、零方差或低分母用空分数及原因表示。ANO-001 实施时根据时序查询、迟到重算与留存需求验证索引和物理结构。[统计设计](ARCHITECTURE.md#33-z-score-统计检测ano-001规划)

[ADR-003](adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md) 的来源队首和恢复、[ADR-004](adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md) 的计费预留、[ADR-005](adr/ADR-005-Knowledge-Version-And-Chunk-Identity.md) 的块身份继续作为约束。[ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md) 记录自动分析与统计检测的关联。

## LOG-003A · V012 检测批次

[迁移](../backend/src/main/resources/db/migration/V012__ordered_detection.sql) 保留 V001–V011。已有事件回填 COUNTED 且 batch_id 为空，按来源取已有 event_time 最大值。新来源初始水位为空。已有告警和分析 JSON 不更新。部署升级需要停止旧版写入端，防止旧代码继续同步检测或写出无任务的事件。

| 数据 | 约束与用途 |
|---|---|
| ingest_batch | 来源内唯一 batch_seq。非空请求键在 actor_id、route、source_id 内唯一。SHA-256 只校验同一键重放。received = accepted + rejected + duplicate |
| source_detection_state | 来源主键，0 ≤ last_completed_seq ≤ last_received_seq。完成事务持行锁推进序号和水位。blocked 仅限制检测 |
| detection_task | batch_id 唯一，复合外键绑定批次、来源、序号。按来源序号唯一。状态只存在任务表。RUNNING 持有租约，终态带完成时间。成功时 accepted = counted + too_late + future_events |
| detection_retry_audit | 记录原任务、管理员、失败码和数据库重试时间，与解锁同事务 |
| security_event | batch_id 与 source_id 共同引用接收批次。保留原外部 ID 唯一约束。事件由 PENDING 转为 COUNTED、TOO_LATE 或 FUTURE_EVENT_TIME |

锁顺序及成本见[学习笔记](learning/log-003a-detection-queue.md)。检测使用数据库时钟与 timestamptz。两个部分索引覆盖待执行和租约过期任务，按批次取事件使用 event_batch，窗口复用 security_event_rule_lookup_idx。管理员重试清零当前周期的尝试次数，审计记录保留。逐次尝试的完整历史、积压监控、采集位置和保留策略仍待实现。

## REV-003 · V013–V014

升级前停止旧写入端和消费者，保留备份。在隔离副本升级至 V012，使用只读事务执行 [impact.sql](../backend/src/main/resources/sql/detection/impact.sql)。仅汇总含非法历史记录的来源。分别查看非法历史 COUNTED、已隔离 FUTURE_EVENT_TIME、满足未来时间要求的 TOO_LATE 候选、来源相关告警和分析数。后两项只表示关联，候选迟到可能确实超时，需按原批次和原规则逐一校验。避免导出原始日志。

[V013](../backend/src/main/resources/db/migration/V013__repair_historical_watermarks.sql) 核对当前 watermark 是否恰等于无批次、COUNTED 且超出自身 ingested_at 五分钟的旧事件。根据接收时刻判断能识别今天已不再超前的错误时间。重建取该来源全部合法 COUNTED 的最大时间，包含 V012 后的进度。仅在结果更小或为空时记录 detection_watermark_repair（来源主键、旧值、新值、纠正时间），按旧值条件更新水位和更新时间。空值表示尚无合法基准，下一批仍检查未来时间。正常来源、合法较新或相同水位不变。核对审计行及收发序号、阻塞状态、告警和快照，再恢复写入。

[V014](../backend/src/main/resources/db/migration/V014__worker_recovery_bounds.sql) 为 detection_task 增加 shutdown_refunded 和 contention_refunded，默认 false，管理员新周期重置。alert_analysis 增加 attempt_deadline，历史运行中任务沿用原 lease_until 作为保守截止，重新领取才分配新期限。终态历史不要求补造尝试时间。

本轮隔离样例及[影响报告](plans/REV-003-Reliability-Hardening.md)不能推断用户数据库规模。水位修复没有重分类事件、回放批次或更改告警及分析。旧 COUNTED 仍可能影响窗口和动态证据。若需纠正，先在副本按来源、批次和窗口生成差异清单，区分缺失历史顺序、外部 ID 缺失等不可确定项。经负责人批准后才可追加审计迁移、按版本重建受影响统计并关联旧结果，保留原日志和 AI 快照。

## REV-003 R-2 · V015 接收时间封顶

保持停写，先完成 V013 的非法时间修复。升级前可在 V014 副本中只读执行以下查询核对预计调整的来源。

```sql
WITH bounds AS (
    SELECT source_id, max(event_time) AS original,
           max(least(event_time, ingested_at)) AS capped
    FROM security_event
    WHERE detection_status = 'COUNTED'
      AND event_time <= ingested_at + interval '5 minutes'
    GROUP BY source_id
)
SELECT s.source_id, s.watermark, b.capped
FROM bounds b JOIN source_detection_state s USING (source_id)
WHERE s.watermark = b.original AND b.capped < s.watermark;
```

[V015](../backend/src/main/resources/db/migration/V015__cap_detection_watermarks_at_ingestion.sql) 在同一事务中修正匹配的来源，并把实际更新的来源、旧值、新值和时间写到 detection_watermark_cap。单次下调大于 0 且不超过 5 分钟。核对上述清单和审计行后再启用新 Worker。当前值与合法旧最大值不一致、无合法记录、空水位或另有准时事件支持同一最大值时均不改动。迁移需扫描历史事件，升级耗时随数据量增长。

只改水位和更新时间，不修改批次进度、分类、规则时间窗、告警和分析快照。待执行批次在新版下使用已保存的接收时间，已完成的误迟到记录不会自动恢复。V013 与 V015 审计相互独立，便于区分非法数据修复和策略过渡。

## AI-003 · V016 自动分析

[V016](../backend/src/main/resources/db/migration/V016__automatic_analysis.sql) 只追加迁移。升级前停止旧版消费者与写入端，旧版分析 Worker 无法处理没有请求账号的自动任务。历史记录默认 MANUAL，不回填自动意图。

| 表 | 约束与用途 |
|---|---|
| analysis_policy_revision / analysis_policy | 初始 v1 关闭。单组织指针 id=1，变更锁定账号和策略版本，追加修订与更新指针同事务完成 |
| analysis_intent | 批次与告警唯一，保留原始计数变化、策略版本、任务 ID 或跳过原因。按可用时间、ID 取队首，按告警查询最近决策 |
| alert_analysis | MANUAL 必须有账号及权限版本，可引用父记录。AUTO 禁止携带账号、权限和父记录，必须有关联组、修订指纹和策略版本。组、修订、模型和提示版本部分唯一 |
| analysis_member | 每次自动任务保存成员告警 ID 与当时命中数，按成员查询可定位同一任务。主告警完整证据快照另存于 alert_analysis |
| analysis_admission | 租约 UUID 唯一。每次通过配额检查的分析尝试计一次，人工使用账号 ID，自动主体为 NULL。独立于模型供应商账本 |

自动与人工合计最多同时持有 1 个有效分析租约，每分钟 120 次、UTC 日 20000 次、月 200000 次。每个人工账号每分钟 60 次。自动主体按管理员设定的分钟和 UTC 日上限，日上限允许为零。领取和准入使用不同的 PostgreSQL 事务级建议锁 1003001、1003002。准入在获得锁后以新的语句读取已提交用量。一次准入覆盖本地检索和最多一次 Mock 推理，失败不退还。操作次数不能用于估算供应商 Token 或费用。

已有证据只追加的前提使规则版本固定时的成员命中数可用于识别更新。未来引入删除、等量替换或统计信号时，应引入显式证据修订号。来源、窗口、触发结果与任务保留见 [AI-003](learning/ai-003-automatic-analysis.md)。

## ANO-001B · V017 统计窗口与证据

[V017](../backend/src/main/resources/db/migration/V017__statistical_detection.sql) 应在停止旧写入端、备份并在副本验证后升级。旧客户端和消费者可能假定告警的 IP 必填并且只识别固定规则。迁移不推断历史覆盖，不回填既有告警或分析。本次只在隔离测试库应用。

| 表 | 数据与身份 |
|---|---|
| anomaly_coverage | 来源和 UTC 五分钟起点唯一。当前只接受内部 SYNTHETIC 标记，COMPLETE、INCOMPLETE、MISSING 必须显式提供。未提供时不创建观测 |
| anomaly_window | 来源、策略版本、起点、修订号唯一，同批同窗只写一次。保存封窗水位、计算截至、覆盖、三项计数、算法及配置。history_ids 以时间顺序冻结当次合格历史的窗口 ID，默认最多 2016 个 |
| anomaly_evidence | 窗口修订与事件 ID 联合主键。只关联该窗 COUNTED 的 SSH 失败和 HTTP 请求，按指标过滤，复用原始事件的外键。成功登录会影响是否为完整零事件窗，但不计入三项指标 |
| anomaly_result | 每个修订每项指标一条。保留观测、样本量、均值、样本标准差、差值、Z 值和结果。缺失、不完整、冷启动和零方差时分数为空 |
| anomaly_link | 保存统计结果与固定规则告警的共享证据关系。关联按事件的来源、IP、类型、状态码和实际规则窗口计算 |
| security_alert | 固定规则仍需 IP。统计规则只允许三个 ANO 编码，IP 为空，statistical_result 指向触发结果。部分唯一索引按来源、编码和窗口起点合并，仍为同一个告警 ID |

写入层只追加窗口、证据、结果与关联。读取旧结果按当时的历史 ID 取数，不动态换成最新修订。数组元素没有独立外键，留存清理必须保护被引用的历史修订。当前不允许在相同策略版本下改变参数。三项指标共享相同的完整性与历史资格，未来增加低流量比例时需要单独的合格历史集合。

检测按来源锁串行，在完成事务内一次读取 64 个待处理窗，按起点翻页，每 16 个窗核对取消并续租。原租约和事务时限保留。大量补录的处理上限、证据留存和真实覆盖生产方式须在 LOG-003B 验证。
