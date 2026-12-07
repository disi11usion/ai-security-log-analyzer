# AI Security Log Analyzer — INIT-005 原始数据库设计

本文件保留首次设计和验证记录。当前可运行的本地版本以 [数据库说明](../../DATABASE.md) 为准。此目录的 SQL 不在 Flyway 迁移路径内。

| 属性 | 值 |
|---|---|
| 任务 | INIT-005 |
| 状态 | 物理设计与迁移已交付，待评审 |
| 日期 | 2026-12-06 |
| 依据 | [已评审的 INIT-004 架构](../../ARCHITECTURE.md) · [SRS](../../REQUIREMENTS.md) |
| 本地运行 | 优先使用 macOS 上的原生 PostgreSQL 与 pgvector，部署阶段再验证 Docker Compose |

## 1. 数据模型与迁移

PostgreSQL 保存业务状态、后台任务、审计和向量。对外资源用 UUID，审计序号和计量账期可用数据库生成的整数。事件和业务时间使用 `timestamptz`，窗口和账期按 UTC 计算。Spring Session JDBC 的毫秒字段依其框架契约保存。IP 使用 `inet` 并限制为单主机地址，应用在写入前归一化 IPv4-mapped IPv6，防止同一地址被分入不同组。成本使用精确十进制 USD，金额估算向上舍入至账本精度。JSONB 用于有界的附加属性、审计之外的安全快照和结构化结果。主键、外键、权限或检索维度使用有类型的列。

```mermaid
erDiagram
    app_user ||--o{ app_user_role : has
    log_source ||--o{ ingest_batch : accepts
    log_source ||--o{ source_event_key : deduplicates
    ingest_batch ||--o{ security_event : contains
    background_job o|--o| ingest_batch : detects
    detection_rule ||--o{ detection_rule_version : versions
    detection_rule_version ||--o{ detection_window : measures
    detection_window ||--o{ window_hit : records
    detection_window ||--o| security_alert : raises
    security_alert ||--o{ alert_transition : records
    security_alert ||--o{ ai_analysis : analyzed_by
    knowledge_document ||--o{ knowledge_version : versions
    knowledge_version ||--o{ knowledge_index : indexes
    embedding_space ||--o{ knowledge_index : groups
    knowledge_index ||--o{ knowledge_chunk : chunks
    ai_analysis o|--o{ model_call : makes
    model_call ||--o{ analysis_context_item : sends
    security_alert o|--o{ security_report : summarized_by
```

| Flyway 文件 | 内容 |
|---|---|
| [V001](V001__identity_ingestion_and_detection.sql) | 身份和会话、来源凭据、任务、采集与检测、告警历史、审计。仅预置两种角色和三条演示规则 |
| [V002](V002__knowledge_analysis_and_usage.sql) | 文档和向量空间、AI 分析及上下文、并发预算和调用账本。真实出站开关初始为暂停 |
| [V003](V003__reports_and_retention.sql) | Markdown 报告、留存配置和手动清理任务 |

Flyway 在 INIT-008/010 接入应用并验证迁移历史。迁移文件应用到持久开发库后，用新版本迁移演进。初始迁移要求 PostgreSQL 支持复合外键按列 `ON DELETE SET NULL`、存储生成列、`gen_random_uuid()` 和列出的扩展函数，具体受支持的服务端与扩展版本在 INIT-010 复核。应用运行账号、数据库迁移账号及扩展安装职责独立。Flyway 负责应用表，会话自动建表关闭。目标版本确定后核对 Spring Session JAR 内置 PostgreSQL DDL 与当前会话结构。通过 Flyway 管理表结构，ORM 配置为校验模式。[PostgreSQL 表约束](https://www.postgresql.org/docs/current/ddl-constraints.html) · [Flyway 版本迁移](https://documentation.red-gate.com/flyway/flyway-concepts/migrations/versioned-migrations) · [Spring Session JDBC](https://docs.spring.io/spring-session/reference/configuration/jdbc.html)

## 2. 身份、采集与幂等

| 表 | 关键字段和约束 |
|---|---|
| `app_user`、`app_role`、`app_user_role` | `lower(login_name)` 唯一，`password_hash` 保存自适应哈希，`enabled` 与 `auth_version` 控制已有会话。用户与角色通过组合主键去重 |
| `spring_session`、`spring_session_attributes` | 会话标识唯一，按到期时间清理会话及属性。会话主体使用稳定的用户 UUID 字符串。授权时校验账户状态与版本，最长会话寿命由应用检查 |
| `log_source`、`source_credential` | 来源保留格式、时区、启停、配置版本、已分配序号。秘密只存服务端密钥计算的 MAC 及密钥版本。同一来源、采集主体最多一个未撤销凭据，轮换沿用 `principal_id` |
| `ingest_batch`、`security_event` | 批次记录互斥计数、行错误和解析策略。成功事件有同来源的复合批次外键。非零接收批次必须有序号和检测任务 |
| `ingest_request_key` | `(actor_kind, actor_id, source_id, route, key_mac)` 唯一。请求正文 MAC 判定重复键内容是否一致，复合外键阻止绑定其他主体或来源的批次 |
| `source_event_key` | `(source_id, external_id_mac)` 唯一，保存首次接收批次及事件正文 MAC。删除事件正文后仍能识别重放 |

**事务顺序。** 事务先锁定 `log_source`，复核来源和凭据、处理相同请求键，再依据事件键台账给各记录分类。为含新事件的批次分配下一个来源序号，登记任务并写最终批次，再批量写事件、外部事件键、请求键、规则版本快照及审计，整体提交。唯一键冲突导致整个事务回滚后重新分类。来源停用、轮换和接收都遵循先锁来源再更新凭据的顺序。用户管理对涉及最后一个 ADMIN 的修改先锁 ADMIN 角色行，再更新账号版本与角色关系。角色失效检查与日志来源鉴权仍由服务端完成。

MAC 对输入使用稳定的长度边界和用途区分。凭据、请求键和外部事件 ID 使用不同的 MAC 用途或密钥。日志中的可选 `external_event_id` 只存可安全留存的规范化标识，后台去重以 MAC 为准。外部事件台账随来源标识持续保留，无外部 ID 的合法事件仍可重复。草案将请求键重放保证设为自接收起 30 天，过期后可在受控事务复用。密钥改版须保留去重能力，既有摘要需要旧密钥才能重算查询值。各版本查重须在同一来源锁内完成，且在保护期内不能直接移除相关旧密钥。事件计数与窗口命中数分别持久化，便于解释接收重复与检测重复的差异。

## 3. 任务、窗口与告警

| 表 | 关键字段和约束 |
|---|---|
| `background_job`、`job_attempt` | 保存任务类型、下次运行、租约、尝试序号、重试周期及原因。业务行通过复合外键限制关联的任务类型。尝试主键 `(job_id, attempt_no)` |
| `source_detection_state` | 每来源一行，`next_sequence` 为可领取的队首，`watermark` 为上次已提交的最新事件时间 |
| `detection_rule`、`detection_rule_version`、`batch_rule_version` | 规则活动版本指针与不可变版本，批次保存当时可用的版本集合。复合外键阻止把规则指针指向其他规则 |
| `detection_window`、`window_hit` | 窗口键 `(rule_version_id, source_id, group_ip, window_start)` 唯一，贡献 `(window_id, event_id)` 唯一。贡献保留原始事件 ID 与最小的事件时间及类型，活跃事件链接可因留存清理置空 |
| `security_alert`、`alert_transition` | 每窗口最多一条告警，外键绑定来源及窗口时间。按预期修订号更新状态，并增加 `(alert_id, revision)` 处理历史 |

队列领取事务按任务类别扫描到期候选，检测额外连接来源当前序号，`FOR UPDATE OF job SKIP LOCKED` 只锁任务行。领取写入租约、递增尝试序号并登记尝试。检测提交按**任务行 → 来源检测状态行 → 窗口行**序列上锁，检查任务仍为当前尝试、租约有效、且序号匹配队首。同一批涉及多个窗口时按规则版本、来源、IP 和时间稳定排序。通过唯一键写入贡献，以实际新增贡献数增加窗口计数。达到阈值时创建告警。告警证据读取该窗口已有贡献，跨阈值前后的证据均可追溯。

计数、告警、事件检测标记、批次检测摘要、来源水位和任务成功状态一起提交。超出迟到边界或未来容差的事件仍可查询，缺 IP 的跳过原因进入检测摘要。批前水位允许迟到 5 分钟，拟取未来容差 5 分钟。接收时将两者固定在批次行，重试沿用原值。队首最终失败时不推进序号，管理员重试开启新周期并保留尝试历史。租约过期后旧尝试不能更新业务状态。[PostgreSQL SELECT 和行锁](https://www.postgresql.org/docs/current/sql-select.html)

## 4. 知识、向量与 AI 引用

| 表 | 关键字段和约束 |
|---|---|
| `embedding_space`、`knowledge_catalog` | 向量空间绑定供应商、模型、模型修订、维度、距离与预处理版本。目录保存活动空间及切换修订号 |
| `knowledge_document`、`knowledge_version` | 保存发布修订、撤回或删除时间、原文版本、标题、来源、许可和数据分类。公开授权与合成资料才具备真实出站资格 |
| `knowledge_index`、`knowledge_chunk`、`knowledge_publication` | 每个构建绑定文档版本、空间、分块策略及任务。分块在构建内按序号唯一，原文定位使用规范化文本的 Unicode 码点半开区间。向量维度由空间复合外键和 `vector_dims()` 双重检查，拒绝零向量 |
| `ai_analysis`、`analysis_request_key` | 分析固定发起人、告警、规则快照、候选证据、Prompt 与配置版本。人工重试引用同告警的既有分析。请求键按发起者、告警和路由隔离 |
| `model_call`、`analysis_context_item` | 每次出站尝试关联用途和所属分析或构建。实际发送的引用清单以 `(call_id, alias)` 唯一；条目只关联一种证据。成功分析只能关联自身一次调用，应用在结果提交时校验该调用是成功 Chat |

构建任务可增量保存分块和成功向量。发布事务先锁任务，再读锁知识目录、锁定文档，并复核发布修订、租约和分块完整性，随后切换该文档在目标空间的发布指针。空间切换先独占锁定目录，再核对目标发布集合。撤回和删除按目录、文档顺序加锁，更新发布修订与可见性，让旧构建无法重新发布。检索先得到活动空间，同一空间内只读取当前已发布且可见的 READY 构建；再按余弦距离排序。空间切换后需复核查询向量版本。初始采用精确检索，向量列支持各空间的独立维度，发布过滤和复合约束防止串用。[pgvector 存储与检索](https://github.com/pgvector/pgvector#storing)

分析创建时只存候选事件 ID 和必要脱敏规则快照。出站前按照当次实际发送内容持久化引用别名；最终结果逐项验证成功 Chat 的清单。应用检查清单中的日志属于告警窗口、知识分块在出站时可见、权限和脱敏状态有效。事件清理后按稳定 ID 查询已过期证据。知识软删除时在同事务撤回可见性，后续清空原文、分块正文及向量，保留失效引用所需的安全版本标识。原文定位与展示结果在逐请求权限检查后返回。

## 5. 预算、报告与留存

### 5.1 预算原子预留

`model_budget_period` 按 `(period_kind, starts_on)` 保存 UTC 日、月额度以及请求数、Token、USD 的预留与结算。真实请求先锁 `model_dispatch_gate`，再按**日账期 → 月账期**锁定额度，原子占用并发容量并写 `model_call`。计量鉴权配额包含已结算、未完成和未知用量。缺少经确认的价格时，只有获授权且未配置货币硬限额的模式可以按请求和 Token 硬限额执行。只有在 `RESERVED → SENDING` 条件更新提交后才发送。预算事务无外部 I/O。

同一调用的结算、恢复和对账使用相同的锁序，再锁调用行并校验当前状态。从 `SENDING` 结算时按原账期扣减预留、增加实耗。未发送的过期预留可释放。需要同时提交分块或分析结果时先验证任务租约，再进入预算锁序。旧工作器可完成调用计费对账，其业务结果提交必须受租约约束。若已进入发送阶段但用量未知，保留账期预留，调用标记 `USAGE_UNKNOWN`，在客户端调度截止后释放并发槽位。恢复不得重放已标记发送的同一次调用。遇到供应商实耗超过预留，记录真实实耗并暂停新调用。普通 Mock 调用单独记录，不绑定真实预算周期。快照中保持价格版本、计费 Token 上限和独立请求尝试，避免用当前价格回写历史。

### 5.2 报告与可追溯清理

`security_report` 约束单告警与时间段两种输入互斥。只读一致性快照获取数据后，将安全 Markdown、生成时刻和引用标识持久化。下载和预览读取同一存档，预览可额外显示引用当前是否失效。Markdown 明示引用的可用性取决于留存。用户操作和清理结果记录在 `audit_event`。应用账号对审计表日常只有追加及读取权限，过期审计删除交给受约束的清理角色或例程，且由受授权的清理任务触发。

`retention_policy` 初始为日志 90 天、审计 180 天、请求键 30 天。日志按 `ingested_at` 清理，防止刚导入的历史样本被立即删除。过期阈值以发起清理的时点和当时政策固定。检测未成功批次不清理事件；成功批次删除过期事件时，复合外键只将命中记录的 `live_event_id` 置空，不减少历史计数。清理按有界批次提交，删除计数和任务进度同行更新，重试只处理尚未清理的记录。报告、告警和分析按调查需要保留，日常清理不级联删除。长期留存期限和超大知识集回收按后续部署需求确认。

## 6. 初始索引与容量验证

| 读写路径 | 索引与理由 |
|---|---|
| 日志分页与筛选 | `(event_time DESC, id DESC)` 稳定分页。源、IP、级别与事件类型各有时间前缀组合，常见过滤测 `EXPLAIN (ANALYZE, BUFFERS)`。关键词针对标准消息文本，使用 `pg_trgm` GIN 支持包含匹配 |
| 导入、检测、清理 | 请求键和外部事件键主键防重；来源序号唯一；任务的待处理与租约过期使用部分索引；批次事件按时间读取；清理沿接收时间和审计时间索引扫描 |
| 调查与统计 | 以告警窗口时间排序，按状态或来源走组合索引。规则严重度从窗口对应规则版本读取。告警证据按窗口主键前缀查询，分析历史按告警和创建时间获取 |
| 知识与预算 | 用发布指针与空间索引先限定可检索分块，暂定精确余弦排序。实时并发数扫描未结算的真实待发送或发送中调用，账期行以唯一键加锁 |
| 分区 | MVP 使用普通表，避免早期把时间分区键引入全局去重和跨表引用。用 SRS 的 10 万条查询、每秒 100 条批量导入和检测延迟目标验证，再按写入开销、表体积与清理运行情况评估分区策略 |

回归重点是并发重放、外部事件台账保留、待处理日志与任务的一致性、旧租约提交保护、阈值更新前后的证据、删除后的可追溯性、不同空间与维度拒绝和预算不会并发超卖。部分索引的查询谓词应与索引条件一致。短关键词和低选择性过滤可能仍需扫描，应在实际查询和数据分布下验证。[PostgreSQL 部分索引](https://www.postgresql.org/docs/current/indexes-partial.html) · [pg_trgm](https://www.postgresql.org/docs/current/pgtrgm.html)

## 7. 本地开发与验收

macOS 使用本机 PostgreSQL 服务及与其主版本匹配的 pgvector。工具可通过 PATH 或本地安装路径调用。INIT-010 在专用开发数据库内验证 `pg_isready`、`SHOW server_version`、`pg_available_extensions`、`pg_extension` 及向量查询。数据库管理员预先启用 `vector` 扩展，Flyway 迁移账号拥有应用 schema 的 DDL 权限。应用连接配置从环境变量或被忽略的本地秘密文件读取。日常开发只运行本地服务，INIT-011 用 Java 21、Maven Wrapper 和本地数据库跑端到端验证。

| 需求 | 数据库验收 |
|---|---|
| DR-01、AT-01 | 账号唯一、撤销会话、来源凭据轮换和越权写入 |
| DR-02、AT-02、NFR-REL-01 | 混合批次、重复事件、同键异内容冲突、回滚及提交后重放 |
| DR-03、DR-04、AT-03/04 | 原版本重放、队首失败、旧租约拒绝、窗口证据去重、告警状态历史和清理 |
| DR-05、AT-05 | 向量维度、发布和撤回、来源定位、空间隔离和历史引用 |
| DR-06、AT-06/07、NFR-COST-01 | 引用属于成功 Chat 的快照、并发预留、幂等结算、未知用量、跨期对账 |
| DR-07、AT-09/10、NFR-REL-03 | 报告快照、审计、备份恢复，保留报告和待执行任务 |

INIT-005 的迁移及约束检查使用隔离的 PostgreSQL 引擎执行，具体结果见 [开发进度](../../PROGRESS.md)。原生 PostgreSQL 连接、Flyway 历史、双连接并发、查询压测和备份恢复在后续任务验证。
