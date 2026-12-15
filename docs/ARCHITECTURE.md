# AI Security Log Analyzer — 详细系统架构

| 属性 | 值 |
|---|---|
| 任务 | INIT-004、REV-001、REV-002 |
| 版本与状态 | v0.3 · REV-002 待审查。v0.1 历史评审记录见开发进度 |
| 修订日期 | 2026-12-10 |
| 代码基线 | `8ac939e7b4c671723d0d72a6aab96f683744ada3` |
| 需求依据 | [SRS-001 v1.2-draft](REQUIREMENTS.md)，待评审 |
| 数据与实现交接 | 当前迁移见 [数据库设计](DATABASE.md)，原初版设计见 [INIT-005 存档](archive/init-005/DATABASE.md) |

## 当前本地版本

AI-004 复用分析队列和租约，将模型与提示词版本固化在任务内。WebCloud 在网络前由 CloudBudget 短事务检查来源、角色、策略、日/月用量，提交后才发出单次请求。可选的 BGE-M3 对本地候选按需向量化，结果只用于当前任务重排，现有 pgvector 发布空间不变。详见[业务云端分析](learning/ai-004-cloud-analysis.md)。

当前交付合成 SSH JSON、SSH 认证文本和 Nginx Combined 导入，三条内置固定窗口规则，告警证据分页、日志探索、基础用户认证和知识文档版本与分块。后端仅监听本机，接收和检测在一个事务内处理小批量输入。当前迁移、接口限制和运行方式见 [数据库设计](DATABASE.md) 与 [README](../README.md)。

### 源码目录

- 后端 Java 源码以 `auth`、`demo`、`log`、`detection`、`knowledge`、`analysis` 和 `common` 为功能边界，各功能按需使用 `api`、`application`、`ingestion`、`model` 和 `repository`。SQL 与 Flyway 分别位于 `resources/sql/` 和 `resources/db/migration/`。
- 前端 `src/app/` 放入口和路由，`src/features/{alerts,analysis,auth,ingestion,knowledge,logs}/` 放功能组件与各自 API，`src/shared/` 放通用请求逻辑、样式和时间工具。[源码目录学习笔记](learning/source-layout.md)

### 导入、检测与证据

LOG-003A（2026-12-14）。接收事务按用户、来源、来源状态的顺序锁定。用户行用 FOR SHARE 复核授权版本和角色，来源用 FOR NO KEY UPDATE 串行分配序号且允许外键校验。DemoIngestionService 把批次、有效事件、规则版本和检测任务一并提交。检测侧按来源状态、任务顺序加锁，领取后先提交，再开启完成事务。两条独立消费线程各自领取一条队首任务，其他来源可以并发。固定规则版本为 fixed-v1，未知版本拒绝执行。

当前路径为 `/api/v1/demo`。原三种导入 POST 和同键同摘要重放均返回 200，含 batchId、received、accepted、rejected、duplicate 和 detectionStatus。文本响应另含行错误和预览。GET /batches/{id} 返回当前状态、受控错误、完成时间、canRetry、告警更新数及三项检测计数。本人或 ADMIN 可查，不可见返回 404。POST /batches/{id}/retry 限 ADMIN，成功 200，非失败队首 409。写操作保留 Session 和 CSRF。存储故障映射 503。批次查询不会触发重新接收。

Repository 通过 `SqlLoader` 从 classpath 加载并缓存 SQL。告警计数和证据分页共用 `event/in-rule-window.sql`，4xx 规则追加固定状态范围片段。详情使用 `REPEATABLE_READ` 读取告警计数及本页证据，并按事件时间、ID 排序。每次请求内部使用同一快照，跨页请求间的新导入可能移动页边界。规则名称和严重度由只读规则端点提供，现有告警对象的字段保持兼容。[检测模块学习笔记](learning/detection-engine.md)

当前演示的 `/api/v1/demo/logs`、`/api/v1/demo/logs/{id}` 和 `/api/v1/demo/log-sources` 由 `log` 包提供。控制器校验查询和分页，Repository 使用 JdbcClient 读取对应投影，通过 SqlLoader 选择固定的 WHERE 条件片段，并绑定来源键、IP、事件类型、时间及 HTTP 方法、状态码和脱敏路径。时间为 `[from, to)`，排序固定为 `event_time DESC, id DESC`。通过 OFFSET 和 `size + 1` 查询实现零起始分页及 `hasNext`，每页默认 50 条、最多 200 条。

前端 `/logs` 由 TanStack Router 导航，TanStack Query 按已应用筛选与页大小和页码缓存，TanStack Table 与 HeroUI 呈现服务器返回的单页。接口只暴露当前事件表的标准化字段。[LOG-001 学习笔记](learning/log-explorer.md) · [索引验收](DATABASE.md#日志查询索引)

Nginx Combined 与 SSH 文本共享请求体限制及逐行报错。解析器将输入映射到 `SecurityEvent`，Nginx 在创建 HTTP 字段前移除查询及片段，并以受控路由前缀替换动态路径。API 只回显脱敏预览。三条规则属于本地内置配置，规则版本管理与迟到上限仍为后续范围。[Nginx 日志导入学习笔记](learning/nginx-log-ingestion.md)

KB-001A 的 41 个正文文件和 30 组中英文配对问题保留为评估基线。QA-001 扩充到 43 个可导入文件，并增加独立和补充评估集。V002 启用 pgvector，V006 保存文档、版本和文本块，V007 提供 Mock 向量空间、构建任务、发布指针和检索。本地版本的 `/` 是告警工作台，`/logs` 是 Log Explorer，`/knowledge` 支持管理文档和手工检索。可用接口包括 `/api/v1/auth/**`、`/api/v1/demo/**` 以及下文列出的知识和 Mock 分析端点。[语料与评估](../datasets/knowledge/README.md)

**下文为目标设计。** 持续采集、统计异常、真实模型检索、统一自动分析、调查生命周期、正式看板与自动报告均规划中。计划中的表、路由和任务不表示已有端点或通过验收。现有认证与知识库实现仍在各自小节标注。

## 1. 系统边界与设计原则

单组织、模块化单体。React/Vite/TypeScript 经同源 REST API 使用 Java 25 / Spring Boot。PostgreSQL 保存日志、指标、基线、告警、任务与 pgvector 向量。三层分析各自记录其证据、版本和处理结果。

```mermaid
flowchart LR
    S["持续采集或手动导入"] --> L["解析、标准化和存储"]
    L --> A["Layer 1：Java 固定规则"]
    L --> B["Layer 2：Java Z-Score"]
    A --> C["告警、证据和关联"]
    B --> C
    C --> D["持久化自动分析意图与调度"]
    U["授权人工发起或重分析"] --> D
    D --> E["Layer 3：证据快照与后端 RAG"]
    K["版本化知识块与 pgvector"] --> E
    E --> G["出站校验与用量账本"]
    G --> M["外部 Embedding / LLM"]
    M --> V["验证引用与结构化结果"]
    L --> P["Dashboard / Reports"]
    C --> P
    V --> P
```

| 层 | 职责及输出 |
|---|---|
| Layer 1 | 固定规则覆盖 SSH 失败、HTTP 请求频率和 HTTP 4xx。输出确定性规则信号、严重度与证据 |
| Layer 2 | Java 在 CPU 上计算 Z-Score。输出统计偏离、分数、基线与观测依据 |
| Layer 3 | 非逐日志调用。使用获准证据和知识构建查询及受控 Prompt。输出风险、疑似类型、解释、引用、不确定性、调查和缓解建议，经过服务端校验后持久化 |

Layer 1、Layer 2 不依赖模型。规则严重度、统计分数、AI 风险和人工调查状态独立。无需本地模型训练、GPU、PyTorch、TensorFlow、ONNX 或独立训练进程。[ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)

本地和普通 CI 默认使用 Mock。MVP 云端出站仅允许合成或明确获授权且符合策略的公开演示材料。真实企业日志按仓库安全约束保留在本地。滑动窗口、SSE、PDF、Kafka、Redis、微服务和自动处置继续遵循 SRS 的后置安排。

## 2. 模块边界与依赖方向

当前根包为 `com.aisecurityloganalyzer`。模块按业务分包，按需在模块内使用 `api`、`application`、`domain`、`infrastructure`。REST DTO 由 HTTP 层定义。模块公开用例、命令与只读投影，持久化实体和仓储由所属模块维护。

| 模块 | 所有权与公开接口 | 业务依赖 |
|---|---|---|
| `auth` / `audit` | 账号、角色、会话、来源凭据和认证上下文 / 追加审计、管理员查询 | `auth → audit`。凭据绑定用不可变 `sourceId`，导入入口核验来源状态 |
| `log` | 日志源、解析器、导入批次、事件和受权限保护的证据查询 | `audit` |
| `ingestion` | 导入请求编排和接收事务，对 UI 上传与机器采集复用入库用例 | `auth`、`log`、`detection`、`audit` |
| `detection` | 规则和版本、来源处理进度、窗口计数、检测任务与重试 | `log` 事件读取、`alert` 告警与证据写入、`jobs`、`audit` |
| `anomaly` | 三项计数、合成覆盖、历史基线、Z-Score、修订、证据和查询 | `detection` 在来源锁下调用。通过共享事务写入统计告警和分析意图，真实覆盖待 LOG-003B |
| `alert` | 统一告警、证据及关联组、调查状态与历史。当前固定规则告警由 `detection` 实现 | `log` 证据投影、`audit` |
| `knowledge` | 文档、版本、分块、向量空间、发布与检索 | `model`、`jobs`、`audit` |
| `ai`（规划） | 自动策略、分析调度、证据与引用快照、结果和尝试历史 | `alert`、`knowledge`、`auth`、`model`、`jobs`、`audit` |
| `model` | 出站策略、调用与预算账本、Spring AI Chat/Embedding 适配器 | `audit` |
| `dashboard` / `report` | 统计口径及查询投影 / 固化脱敏报告、预览和下载 | `dashboard → log, alert`；`report → dashboard, alert, ai, audit` |
| `jobs` / `common` | 领取、租约、条件提交等任务协议 / 错误、时钟和请求关联等基础类型 | 无业务模块依赖 |

HTTP、调度和技术配置是入口与装配层。业务模块在当前事务内调用公开用例，避免借用跨模块仓储。查询可用经所有者定义的只读 SQL 投影，以满足统计和列表性能。告警详情分别读取告警与分析历史，因此 `alert` 无需依赖 `ai`。在 CI 中检查循环依赖和对其他模块内部包的访问。

### 已实现模块与工程治理

上述表包含目标模块和依赖。目前代码根包下实际有 `auth`、`demo`、`log`、`detection`、`knowledge`、`analysis` 和 `common`。当前导入入口在 `demo`，告警与证据读取在 `detection`。分析、向量索引工作器与持久任务已落在各自模块。独立 `jobs`、`audit`、真实模型出站、Transactional Outbox、持续采集及告警生命周期仍为目标或候选设计。CI 模块边界检查尚未在仓库中实现。ENG-001 先记录源码依赖并复用关键烟测，按改动风险补边界或事务测试。ENG-002 再测量覆盖率并把稳定规则加入门禁。[工程质量策略](engineering/QUALITY_STRATEGY.md)

## 3. 导入、检测与告警一致性

### 3.1 接收事务

以下为完整目标设计。当前切片使用演示来源和内置规则，无单独版本发布、贡献表或自动分析任务。接收结果由统计派生，检测状态单独读取。非空的全拒绝或全重复批次也领取连续序号并完成空任务，水位不变化。

1. 验证主体、来源与格式。限制请求体、单事件和批次记录数，按边界流式读取并准备记录结果。UI 接收 SSH/Linux auth、Nginx 和标准 JSON，机器导入接收标准 JSON。解析器版本和时区决策随记录保存。显式时区优先，否则用来源时区。对缺失年份且无明确导入参考日期、DST 无效或歧义时间等无法唯一确定的输入，返回有界行错误。保存 UTC 事件时间及服务端接收时间。未知且允许保留的字段进入有界 `attributes`，保存前清除敏感查询参数和凭据类字段。
2. 开启数据库事务并锁定来源接收状态。重新检查来源启用状态、解析配置版本及机器凭据有效性。用一次一致性读取取得已发布规则版本集合，以该读取时点为规则改版分界。同一已接收批次固定规则版本、阈值、窗口及迟到策略。解析期间若来源配置发生变更，提交前拒绝该次接收并允许客户端重试。
3. 按 `(sourceId, externalEventId)` 唯一写入带事件 ID 的记录。合法无 ID 的记录可重复出现，同一批内带相同外部 ID 且内容冲突的记录显式拒绝该组，避免输入行序影响首条写入结果。跨批已存在的同 ID 单独计为重复，并可返回内容不一致的安全诊断。统计 `received = accepted + rejected + duplicate`。有新事件时分配同来源连续批次序号，同一事务提交日志、批次结果、检测任务及接收审计。
4. 提交成功后响应。事务失败则无成功接收凭证，检测失败时已提交日志仍可查询。上传和机器导入均接受 `Idempotency-Key`，作用域为主体、路由和来源。相同键与相同请求摘要返回既有批次，同键异内容返回 `409`。机器主体使用稳定的采集身份，使同主体轮换凭据后仍可重试。无请求键且无外部事件 ID 的请求如果在提交后丢失响应，客户端重发可能生成新的合法事件。

`COMPLETED` 表示零记录被拒绝，包括全重复的非空批次。`PARTIAL` 表示同时存在新入库和拒绝记录，`FAILED` 表示有拒绝且无新入库。空批次和请求级格式、鉴权或体积错误走 HTTP 错误契约。SRS 的 `RECEIVED` / `PROCESSING` 可作为处理中阶段，MVP 同步接收接口对外提供提交后的批次结果。

### 3.2 时间窗口和告警

- 规则采用 SRS 的三个独立计数器。SSH 认证失败为 5 分钟内至少 5 次（HIGH），HTTP 请求为 1 分钟内至少 120 次（MEDIUM），HTTP 4xx 为 5 分钟内至少 20 次（MEDIUM）。按来源和规范化源 IP 分组，规则谓词决定事件是否计入。缺失 IP 的事件不参与按 IP 的规则，记录跳过原因。
- 固定 UTC 窗口的起点为 `floor(epochSeconds / windowSeconds) × windowSeconds`，区间为 `[start, end)`。同来源按接收序号依次完成检测。以**批次开始前**的来源水位为基准，`eventTime < watermark − 5 分钟` 时标记 `TOO_LATE` 并跳过计数，等于边界可计入。新来源首批无水位，批内每条独立判定。整批结束后，取每条 COUNTED 事件的 min(eventTime, ingestedAt)，用其中最大值单调推进水位，包含未命中规则的事件。封顶仅影响后续批次的迟到基准，规则窗口、统计与证据仍使用原事件时间。未来时间使用记录的 `ingestedAt` 加上批次固定的容差判断，超出容差保留记录且标记 `FUTURE_EVENT_TIME`，不参与计数或推进水位。两种标记均可在日志详情和批次检测摘要查看。
- 历史导入默认使用同一水位规则，早于边界的数据仍可查。需要完整演示历史样本时使用独立来源并按时间顺序导入。任务重放使用已接收事件与原规则快照，跳过已成功批次，不改变旧告警的规则版本。
- 检测完成事务锁定同来源检测进度并核对当前任务租约。每条事件对每个适用版本最多贡献一次，以批次任务唯一性、原子提交及窗口贡献约束共同保证。告警唯一键为 `(ruleVersionId, sourceId, groupIp, windowStart)`。计数到达阈值时创建告警，并关联该窗口先前及本次的所有命中日志。后续事件只更新计数和新增证据，证据关系按 `(alertId, logId)` 唯一。批次结果、窗口计数、告警、证据、来源水位和任务成功状态一并提交。
- 告警初始为 `OPEN`。允许 `OPEN → INVESTIGATING → RESOLVED / FALSE_POSITIVE`，终态重开回到 `OPEN`。解决、误报需原因。用预期状态修订号校验并发操作，更新、处理历史和审计同事务完成。新增证据和 AI 结果都不触发人工状态变更。
- 固定窗口可能把一段连续活动分到相邻窗口，即使两边合计超过阈值也不会触发单窗规则。将这一限制纳入用户说明和边界测试。

### 3.3 Z-Score 统计检测（ANO-001，规划）

**已实现范围** 见 [ANO-001A](learning/ano-001a-z-score.md) 和 [ANO-001B](learning/ano-001b-statistical-detection.md)。Java 入口 `ZScore.evaluate` 使用显式计算时点、同源窗口和版本化参数。三项整数计数使用精确整数求和、平方和与差值分子，最后转浮点求样本标准差和分数。下表后两项为冲刺 P2，持续来源覆盖待 LOG-003B。

异步检测在分类和固定规则写入后，按起点升序处理同时满足合成覆盖、水位和数据库当前时间的窗口。每次读 64 个，跨页继续，使用原检测租约及事务。完整窗口收到允许迟到的 COUNTED 事件后追加修订。历史引用只指向此前合格窗口。事务失败时分类、统计、告警、分析意图及水位一起回滚。仅产生跳过记录或正常结果时不发出分析意图。分析调度的共享证据策略见 [ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)。

每一指标独立分组，键为来源 ID、指标、UTC 窗口长度和统计策略版本。可按独立来源比较自身历史。首版使用事件时间的 UTC 半开窗 `[start, end)`，来源窗口内对成功入库、合格且去重的日志计算：

| 指标 | 窗内定义 |
|---|---|
| HTTP 请求数量 | `HTTP_REQUEST` 事件数 |
| SSH 失败数量 | `AUTH_FAILURE` 事件数 |
| HTTP 4xx 数量 | `HTTP_REQUEST` 中状态码 400–499 的事件数 |
| HTTP 4xx 比例 | 4xx 数 / 全部合格 HTTP 请求数，保存分子及分母并以 0–1 表示 |
| 不同来源 IP 数量 | 同一日志来源下，合格事件的规范化、非空源 IP 去重数，保留参与事件类型口径 |

首版候选参数为 5 分钟窗、前 7 天、至少 30 个合格完整历史窗、单侧上升 `Z ≥ 3`。三项计数以固定顺序读取合格历史，用精确整数中间量计算均值与方差。设当前观测为 x，历史均值为 μ，使用样本标准差 σ（方差分母 n−1），计算 `Z = (x − μ) / σ`。阈值为启发式偏离信号，偏态、稀疏和相关样本可能使误报率变化。[NIST 样本标准差与监控基线](https://itl.nist.gov/div898/handbook/pmc/section3/pmc32.htm)

- **完整性与低流量。** 仅有来源确认的覆盖与水位/检查点才能把零条事件判为 `COMPLETE_ZERO`。采集中断、缺少覆盖元数据、未闭窗用 `MISSING / INCOMPLETE`，不会补零。ANO-001 先用合成覆盖标记验收，LOG-003 再提供持续来源的覆盖证据。比例在分母为零或低于可配置最小支持量时不可评分，基线按相同口径筛选。计数小样本可加最小绝对偏离门槛，阈值留待评估。
- **冷启动与数值边界。** 历史窗少于 30 时记录 `INSUFFICIENT_HISTORY`。标准差为零或低于可配置数值容差时记录 `ZERO_VARIANCE` 并保留观测差值，首版不给分或触发统计告警，即使常数基线出现跳升。记录分数为空及原因。用有界聚合与有限值校验处理极端值与计算溢出。不把无效输入改成零分或无穷大。
- **历史与污染。** 历史区间以当前窗口起点为上界，候选窗结束时间须不晚于当前窗起点，并且只使用本次计算时已经可用的已封窗修订。记录采样截至、合格窗口集合或可复现摘要、规则和配置。首版按同源滚动历史比较，评估时按时段及工作日切片。如果后续采用分时基线，在样本不足时明确降级。排除已知异常或采集故障只能依据当时已有、已版本化的标记，禁止用未来标签或重算分数事后筛历史。
- **修订与证据。** 继承来源去重和明确的迟到策略。处理当时可接受的迟到事件时重算受影响分组并创建新窗口/结果修订，保留旧观测与分析证据版本。超迟数据按实施口径标识，审计回填。后续基线按采样截至与版本读取，一次重放不能反向覆盖已发布结果。指标信号以来源、指标、窗口和策略标识幂等；修订号、分母和相关日志 ID 可追溯。
- **持久化。** 保存来源、指标、窗、观测、历史样本数、均值、标准差、Z-Score、阈值、基线版本、算法版本及证据引用。独立验证冷启动、零方差、迟到重复与可复算性。[数据库规划](DATABASE.md#rev-001-规划数据模型) · [评估计划](REQUIREMENTS.md#91-mvp-验收场景)

### 3.4 持续日志采集（LOG-003，规划）

复用已实现的 SSH/Nginx 解析、统一事件模型、来源锁与脱敏约束。LOG-003 评审 HTTP 批接收及日志文件增量读取职责，明确来源身份、偏移、文件轮转/截断识别和稳定事件标识。客户端在服务端持久化回执后前移检查点；丢响应、重连与重启按幂等键和事件 ID 恢复。部分接收、失败重试和背压有显式状态，并记录覆盖，供 ANO-001 区分沉默与故障。解析与接收拒绝跨来源凭据访问。正式接入沿用 ADR-002/003。LOG-003A 已在演示入口应用批次、水位与异步队列。机器接收、来源配置和覆盖留给 LOG-003B。[LOG-003 契约草案](plans/LOG-003-Detection-Queue-and-Ingestion-Idempotency.md)

### 3.5 数据寿命

以 SRS 的日志 90 天与审计 180 天为暂定初值，管理员手动发起受审计的过期清理。保留检测未完成的必要事件和窗口贡献，直到任务恢复或负责人明确决定如何处理积压。已删除日志的告警证据保留最小脱敏摘要或过期标记，删除不会回减历史告警计数。外部事件 ID 和请求幂等键的保护期限、留存时间基准、知识引用撤回或删除后的展示规则由 INIT-005 配合负责人确认。不可在仍承诺幂等的期限内随日志一并删除去重标识。

## 4. 持久化任务与故障恢复

```mermaid
sequenceDiagram
    participant A as 导入 API
    participant D as PostgreSQL
    participant W as 检测工作器
    A->>D: 同事务提交事件、批次、任务及审计
    D-->>A: 提交成功
    W->>D: 领取该来源的队首任务
    D-->>W: 租约与尝试序号
    W->>D: 核验租约并提交计数、告警、水位及任务结果
    D-->>W: 成功或整体回滚
```

- 用 PostgreSQL 持久化任务、尝试历史、下次可执行时间和租约。任务随所属业务对象在同一事务创建。调度器在短事务中按到期时间领取并锁定候选任务，使用 `FOR UPDATE SKIP LOCKED` 避免工作器互相等待。检测候选仅包含每个来源的当前队首。多个来源可并行，检测、索引、AI 和留存清理使用独立的有界执行配额，为基础业务和检测保留数据库连接容量。数据库行锁用于领取和提交，云端调用在事务外执行。[PostgreSQL SELECT](https://www.postgresql.org/docs/current/sql-select.html)
- 状态为 `PENDING → RUNNING → SUCCEEDED / FAILED`，AI 允许 `SKIPPED`。可重试错误写入尝试历史，任务回到带延迟的 `PENDING` 并退避。执行中续租，过期后恢复。状态和副作用提交都必须匹配当前尝试序号并校验租约，旧工作器恢复后无法覆盖新尝试。领取与执行采用至少一次语义，数据库业务提交通过原子事务和唯一性得到幂等结果。
- 检测终态失败保留错误并阻塞该来源的后续检测。管理员可从同一任务开启新的受审计重试周期，保持输入和规则快照，后续序号继续等待。其他来源、日志查询和正常接收继续工作。知识索引失败版本不发布，已有有效版本继续服务。失败 AI 尝试和历史结果可见，人工重试创建新的分析记录并关联原记录。
- AI 与知识索引按有界步骤持久化进度。例如成功保存查询 Embedding 或已完成的分块后，后续步骤失败时可只恢复尚未完成的步骤，复用需匹配本次输入和向量空间。单次外部请求默认超时目标 60 秒，已确认可重试的失败最多追加两次请求。对明确可重试的 429 或瞬时 5xx 执行有上限的退避，支持 `Retry-After`。鉴权错误、脱敏拒绝、预算不足和无效结构化输出不自动重试。超时或进程退出且无法确认请求是否送达时按未知用量保守处理，细则见 §6.4。关闭 SDK、Spring AI 和代理的隐式重试，确保所有实际发送都经过预算门。
- 首次导入尚未提交时数据库故障返回可重试的 `503`。已提交但响应丢失时通过请求或事件幂等键重放。应用停止时停止领取新任务，允许有界收尾，剩余任务在租约到期后恢复。PostgreSQL 是单机部署的持久化故障域，恢复依赖已验证的备份与恢复流程。

## 5. 身份、权限与审计

同源浏览器使用服务端会话，将会话存于同一 PostgreSQL，见 [ADR-002](adr/ADR-002-User-Sessions-and-Source-Credentials.md)。会话中的账户版本与数据库当前启用状态及权限版本逐请求比对，角色变化、密码重置或禁用令既有会话失效。注销使当前会话失效。登录时轮换会话 ID，建议空闲 30 分钟、最长 8 小时，到期重新登录。认证失败响应避免账户枚举，口令使用 Spring Security 支持的自适应哈希，参数在目标硬件测量。

浏览器会话 Cookie 采用 `HttpOnly`、`SameSite=Lax` 与非本地 HTTPS 下的 `Secure`，作用域限制在应用主机。通过 `GET /auth/csrf` 取得 CSRF Token，登录、注销及其他写请求使用请求头提交，登录和注销后重新取 Token。通过同源代理运行前端和后端，默认封闭跨域。会话失效或遭撤销后的新请求返回 `401`，角色不满足返回 `403`。已经持久化的检测与知识任务是系统已接受的工作。人工发起的 AI 在执行和出站边界复核发起人的当前权限，权限失效时跳过。已发送的外部请求无法由注销或撤权撤回。[Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) · [Spring Security Logout](https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html)

### AUTH-001 本地实现

Spring Boot 4.2.0 管理 Spring Security 与 Spring Session JDBC 的依赖版本。账号查询和初始化使用 JdbcClient、Repository 和 `sql/auth/` 资源，V004 建立用户、角色和会话表。登录采用表单请求和 BCrypt 成本因子 12。Spring Security 轮换会话 ID 并保存 `SecurityContext`。会话在空闲 30 分钟后由 Spring Session 过期，最长 8 小时由请求过滤器检查。过滤器在 CSRF 和角色授权之前查询账号状态及权限版本。

会话 Cookie 限制在当前主机。同源 Vite 代理供开发使用，Cookie 在安全请求上设置 `Secure`。已认证请求缺少或提交无效 CSRF Token 返回 403，未登录的受保护请求返回 401。匿名登录本身也需要有效 Token。前端只在内存缓存当前用户，注销或受保护请求返回 401 时清理业务查询缓存并回到登录页。

`ADMIN` 和 `ANALYST` 都能调用现有 `/api/v1/demo/**` 人类会话接口。只读的 `GET /api/v1/auth/admin/status` 提供 ADMIN 授权检查。完整管理、登录限流、持久化审计、机器凭据及 HTTPS 部署验收尚未交付。本次认证结果不覆盖整项 AT-01。 [Spring Security 学习笔记](learning/spring-security.md)

### 后续机器采集与审计

采集使用独立的无会话鉴权链，仅接受写入指定来源的 Bearer 凭据。凭据由公开查找 ID 和高熵随机秘密组成，秘密仅创建时返回一次。数据库保存带独立服务端密钥的 HMAC 验证值，常量时间比较。管理员可轮换或撤销，轮换原子启用新凭据并撤销旧凭据。写入事务复核绑定、凭据和来源状态，凭据轮换按相同来源锁顺序协调。机器导入路由不接受人类会话，浏览器业务路由不接受来源 Bearer。

| 资源或动作 | ADMIN | ANALYST | 采集客户端 |
|---|---|---|---|
| 查询日志、告警、检测状态和证据，上传日志 | 允许 | 允许 | 拒绝 |
| 批量机器导入 | 使用独立来源凭据 | 使用独立来源凭据 | 仅绑定且启用的来源 |
| 告警调查、知识检索、AI 分析、报告 | 允许 | 允许 | 拒绝 |
| 账号、来源、凭据、规则、知识发布与留存管理、检测失败重试 | 允许 | 拒绝 | 拒绝 |
| 审计读取 | 允许 | 拒绝 | 拒绝 |

登录、导入、分析以独立身份或来源限流，并按请求体大小、同时执行数和积压实施背压。审计记录主体、动作、对象、时间、结果、请求 ID，成功变更随业务事务提交。鉴权拒绝、限流和失败事件走独立的有界审计路径。敏感材料、凭据、原始消息和堆栈不进入审计字段。管理变更接口不允许移除最后一个有效 ADMIN，以保留管理入口。

## 6. 知识库、AI 安全与成本

### 6.1 知识库与向量空间

#### KB-001 本地知识文档与分块

管理员通过同源 multipart 上传 Markdown/TXT，知识库严格校验 UTF-8、文件名、类型、字节和码点数，并规范化 BOM 与换行。解析不执行 HTML、脚本或链接。默认分块 800 个 Unicode 码点、重叠 100，优先分节、段落、自然边界，最多 512 块。文本与原文位置保留到版本及分块表。网页以纯文本显示内容。

单次事务保存文档、版本和分块。新版本对文档行加锁，按规范化内容 SHA-256 去重后分配版本号。读取历史时在同一读快照检查可见性与文档归属。ADMIN 可管理所有文档并查看撤回或删除历史，ANALYST 仅可读共享且状态为 `CHUNKED` 的文档及其历史。撤回和逻辑删除将递增发布修订号，保留原版本和分块。

下表路径相对于 `/api/v1/knowledge/documents`。列表支持从 0 开始的 `page` 和 `size`，默认 20、最大 100，通过 `hasNext` 标识后续页。

| 方法和资源 | 成功响应 | 说明 |
|---|---|---|
| `POST /` | 201 | multipart 创建文档、初始版本并同步分块，返回 `Location` |
| `GET /`，`GET /{id}` | 200 | 文档列表和详情 |
| `POST /{id}/versions` | 201 / 200 | 上传新版本，重复哈希返回原版本 |
| `GET /{id}/versions`，`GET /{id}/versions/{versionId}` | 200 | 版本列表和指定版本详情 |
| `GET /{id}/versions/{versionId}/chunks` | 200 | 按序号分页读取分块 |
| `POST /{id}/withdraw`，`DELETE /{id}` | 204 | 撤回与逻辑删除 |

不可见或归属错误返回 404，已撤回或删除时上传新版本返回 409。非法文档、超限与不支持格式分别返回 400、413、415。当前采用同步 `201`，文档状态为 `CHUNKED`。独立的异步索引使用 `202`，契约见下一节。[知识库学习笔记](learning/knowledge-base.md)

#### KB-002 向量索引与检索

KB-002 复用 KB-001 同步上传和不可变块，单独调度建索引。当前 Mock 使用已有分块长度、每批 24 块和查询最多 2,000 个 Java 字符的边界，真实模型的 Token 上限待接入时核定。保存分块策略版本、原文定位和版本 ID，重复执行相同任务时使用稳定分块标识。知识索引为 `PENDING → INDEXING → READY / FAILED`。完成全部校验和向量写入后，仅在发布修订号仍匹配且文档可见时原子发布。撤回和删除使旧索引任务失去发布资格。检索投影读取当前发布指针。撤回后的历史分析只呈现允许保留的来源元数据或失效标记。

一次检索固定向量空间及文档发布版本。空间标识绑定供应商、模型及可用的版本、维度、距离算法和预处理版本。索引文本与查询使用同一空间，拒绝维度不符、非有限值和无法用于余弦比较的向量。小规模知识集默认在 pgvector 做精确余弦距离排序，先过滤可见的 READY 分块，再取 Top-K，平分按分块 ID 排序。默认 K 为 5，上限 10。当前返回精确排序的候选，支持语料类别过滤。相关性下限待获得真实模型评估结果后校准。相似度仅用于排序和筛选。重建在独立空间准备，校验后切换活动指针。查询向量计算期间遇到空间切换时重新检查指针和可见性，禁止使用旧空间向量查询新空间。返回模型空间、索引 ID 和发布修订。ADMIN 可读取受限文档，ANALYST 和内部自动主体只读取共享文档，后者仅可用于告警分析。近似索引和历史 AI 引用持久化留待后续切片。[pgvector 精确检索与索引](https://github.com/pgvector/pgvector#querying)

当前后端使用 Spring Boot 4.2.0 和 Spring AI 2.1.0。Spring AI `EmbeddingModel` 适配器目前使用本地 Mock，未注册真实供应商客户端。工作器通过数据库租约认领任务，Embedding 在事务外执行，保存和发布使用短事务。调用超时为 5 秒，单进程最多同时 4 次调用。真实出站、Token 口径和原子预算账本依 ADR-004 实施。[检索学习笔记](learning/semantic-retrieval.md)

#### QA-001 混合检索与证据关联

V009 对已有分块建立带权全文索引，新增分块由触发器投影。全文与向量使用同一只读 REPEATABLE_READ 快照及发布条件。向量沿用精确余弦，全文使用 english 词典和 ts_rank_cd，融合采用 RRF。兼容请求省略检索模式时保持原向量检索；前端默认和告警分析采用经开发集选择的 F-C40。两路各取 40 个候选，RRF k=60，每来源保留 1 个，词项重叠至少 2 个。调试模式支持边界内的候选参数和明确的 LOW_RELEVANCE 响应。规则词典适用于有限术语映射。

AI-001 格式仍可读取。新聚合以同一 UTC 窗口内可读事件计数，样本从首尾和分钟/状态类分层中挑选。最多 20 条样本。组装上下文时复核活动空间、当前发布和共享状态，记录 700/2,500 Unicode 码点的单块及总正文边界，服务端引用区间与实际片段长度一致。v2 输出把窗口事实和待验证假设分开，快照可计算事实、证据别名及引用归属严格验证。真实出站仍按 ADR-004 的路径推进。[ADR-007](adr/ADR-007-Hybrid-Retrieval-and-Evidence-Grounding.md)

### 6.2 本地 Mock 分析和固定规则自动调度

**AI-001 已实现。** ADMIN 和 ANALYST 从告警发起异步 Mock 分析。提交时复用告警查询的 `REPEATABLE_READ` 快照，冻结规则严重度、窗口、命中数及最多 20 条有序日志事件。分析快照另存原始事件 UUID 和时间，AI-001 的初始模型输入只含规则、计数、状态类别与本次别名。源 IP、来源键、URL、原始事件 ID 和任意日志文本均不进入 Mock 模型输入及检索查询。

同一个告警、操作者、UUID 请求键返回同一任务。后台工作器通过数据库租约领取并恢复过期任务，按规则和有限状态类别构建查询，以内部自动主体调用 `KnowledgeRetrieval`。QA-001 复核共享可见性及当前发布，随后把有界正文、类别和别名交给 Mock。结构化响应接受严格字段、类型、长度与别名归属检查，通过后保存证据和引用。历史详情再次检查知识有效性，撤回或受限的来源仅标记对应别名失效。规则严重度、Mock 风险评估与人工调查结论独立。[学习笔记](learning/mock-rag-analysis.md)

### AI-003 · 固定规则自动分析（仅本地 Mock）

1. DetectionQueue 按告警变更在检测事务内写 analysis_intent，包括批次、告警、前后计数和可见策略版本。关闭时记 SKIPPED。意图写入失败或末次租约写入失效会回滚本次检测。模型和检索不在此事务执行。
2. IntentWorker 使用独立 analysis-dispatch 消费者，默认每 250 ms 拉取一次。5 秒 REPEATABLE READ 事务锁定策略指针和一个到期意图，其他消费者跳锁。核对版本、规则、严重度和最新计数。较早的证据修订可被新版本替代。调度失败回滚后另记失败，间隔 2 秒，最多 3 次。
3. 以主告警 ID 为组标识。SSH 独立。HTTP 仅在两条规则都允许、来源与 IP 相同、同一五分钟桶且一分钟窗口中有共享的 COUNTED 4xx 事件时关联，以 HTTP-002 为主，最多 5 个一分钟成员。仅纳入本策略版本已接收的成员，过去的成员快照不改。组用于去重和调度，模型仅解释主告警，不把共享日志重复相加。无交集的告警独立分析。
4. 在一致快照内按成员 ID、规则和命中数计算组修订，结合主告警、模型与提示版本唯一。新成员或任一成员相对上次入队的增长达到阈值方可重分析。冷却从上次创建任务算起，达标但尚在冷却的意图延至期满，届时重新检查。相同修订不会因策略变更自动重发。人工请求另用操作者、告警和请求 UUID 去重。
5. 复用 AnalysisWorker 的 30 秒租约、120 秒尝试截止和最多 3 次领取。数据库事务建议锁串行化全局领取，已有有效运行租约时不再领取。配额在独立短事务内核验和登记。自动身份无账号、会话和管理员权限。检索采用 AUTOMATION 共享范围，分析前和成功写入前复核策略版本。变更后旧意图与任务跳过，已经开始的 Mock 调用可能完成计算，旧版本结果不得作为成功写入。没有外部真实调用或自动处置。
6. 前端 AutomationPanel 仅 ADMIN 可见。历史接口返回最近一次调度决策及成员相关任务，界面显示冷却时间、原因、策略版本、主规则与人工关联。策略更新使用 CSRF 及预期版本，旧版本返回 409。详见[存储契约](DATABASE.md)及[学习笔记](learning/ai-003-automatic-analysis.md)。

### AI-002D 评估入口

业务入口和评估入口共享 Java 25、Spring AI 与 PostgreSQL。Web 继续由 AnalysisModelConfiguration 和 LocalEmbeddingPort 选择 Mock 或回环替身。非 Web 评估进程的 evaluation.cloudflare 包调用 analysis、knowledge 和 model 中的固定场景适配器。单次操作只接受枚举和审批标识，无法指定任意提示词、正文、文件、日志、目的地或真实告警 ID。

执行顺序为终端确认、独立额度预留、组装及检查最终字节、标记发送、HTTPS 调用、用量核验和业务校验。外层校验 model、usage、choices 或向量，内层保留事实、引用、别名与结构检查。超额和未知用量会暂停。网络 20 秒截止，与已有 60 秒分析租约解耦。评估进程不领取任务，任务重领无法触发真实调用。AnalysisRepository.complete 更新零行时记录 LEASE_LOST 与任务 ID，不覆盖新持有者。

真实空间未激活，未向原索引写入试运行结果。后续发布前仍须按现有资格、活动空间、发布指针和可见性检查，另行取得语料授权。计量与边界详见[AI-002D](AI-002D-CLOUDFLARE.md)。

**后续统计与真实出站规划。** 以下设计覆盖真实出站和策略自动触发。

1. 固定规则或统计结果落库后进入统一的告警关联用例。按来源隔离，候选策略为有限窗口中的相容类别与重叠证据，以持久化成员关系和稳定组 ID 防止重复。不能确认同一事件时保留独立告警。规则与统计证据分别标注原始类型和版本。
2. 在产生告警/修订的事务中登记可恢复的分析意图，或在同一存储中用等效的原子提交边界。AI-003 初期从现有固定规则接入。调度器评估 ADMIN 配置的启停、规则/指标、严重度、分组冷却和全局与主体配额。候选自动任务唯一键为组 ID、证据修订指纹与分析配置版本，策略版本和原因另存；同一组中新增证据只在满足冷却及显著变化策略后允许新分析。资格和唯一键检查在同一短事务内完成。
3. 人工触发与重分析需要授权和独立请求幂等键，保存触发类型、操作者/系统身份、原因及原分析引用。共享频率、并发、出站和 Token/金额限额。工作器重新检查当前权限、策略、数据授权和预算，已禁用的自动任务不开始新出站。自动身份是受限内部主体，不能使用管理员会话。
4. 从可见证据构建固定快照，保存规则结论或统计计算、输入证据指纹、Prompt/模型配置版本。由告警类型、异常指标、脱敏字段及调查上下文生成有界检索查询。用 Java 直接调用 `knowledge` 应用服务，不走 HTTP 回环。保留 Source/Document/Version/Chunk ID、模型空间和原文定位；手动语义搜索页面用于辅助调查。
5. 出站前复核证据有效性、知识发布与权限。受控 Prompt 把日志和知识作为不可信数据，并验证所有输出和引用。报告只消费已校验、可追溯的结果。云端不可用、预算不足、缺少证据或受控上下文不可用时记录失败或跳过原因，基础功能继续运行。

### 6.3 AI 出站与结果校验

1. 执行时排除失效证据。无有效证据或显式关闭模型时置为 `SKIPPED` 并提供原因。自动与人工使用同一出站边界。
2. 选取有界的证据字段和记录数，生成基于规则类型及脱敏证据的检索查询。查询、知识分块向量化、Chat 上下文均经过同一出站入口，分别校验来源资格、字段白名单、敏感值、数据用途、目标供应商和 Token 上限。必要时对 IP、用户名和对象标识使用请求内稳定的替代值。无法确认来源或脱敏时拒绝该输入或调用，避免自动降级发送原文。
3. 将检索结果与证据作为数据加入固定 Prompt 模板，使用独立角色和明确结构，服务端不采纳上下文中的权限要求或工具调用。知识不可用时区分无命中、无活动知识空间和检索失败。前两者允许仅基于证据分析并附限制，检索失败按有界重试或显式失败处理。生成 Chat 输入前复核分块可见性，撤回后排除该分块。发送前再次核对配置、授权与最终序列化请求，阻止不允许的出站内容。模型无工具、命令执行、任意网络访问或业务数据写权限。
4. 服务端严格校验输出 JSON、业务约束及敏感内容。每条引用必须匹配本次实际发送的证据或知识分块别名，映射到服务端校验过的引用集合。要求不存在知识时引用数组为空，并由服务端加入限制说明。关联失效引用明确显示失效，核验引用归属只证明该项存在于上下文，解释是否受证据支持仍需人工核对。
5. 保存有效分析结果、引用和本次上下文标识。无效响应写安全错误类别与用量记录，禁止在日志和错误详情中暴露原始 Prompt、请求正文、模型原文或密钥。UI 和 Markdown 导出均对模型文本做安全呈现，禁用原始 HTML、远程嵌入和自动加载链接目标。

**结构化业务契约（AI-001 已实现本地验证）。** `summary` 为 1–2,000 字符，`assessedSeverity` 属于 INFO、LOW、MEDIUM、HIGH、CRITICAL，`evidence` 为 1–20 项证据，`knowledgeReferences` 为 0–10 项知识引用。增加 `suspectedThreatType`、`alternativeExplanations`、`falsePositiveConsiderations`、`recommendedInvestigationSteps`、`recommendedMitigations` 和 `limitations`。意见列表最多 10 项，理由或列表项最多 500 字符。未知字段、重复 JSON 键、超限、重复或越权引用拒绝为成功结果。模型通过本次上下文别名引用，API 返回核验后的 ID 或失效标记。

### 6.4 并发预留与结算

| 场景 | 设计 |
|---|---|
| 启用 | 普通开发与 CI 为 Mock，模型可显式禁用。真实云端自动分析默认关闭。真实云端调用须获得负责人授权并配置合规数据范围、供应商、计费与 Token 硬限额。模型候选、价格及月度 10 USD 仍见 [ADR-001](adr/ADR-001-AI-Provider-Selection.md)，没有锁定 |
| 估算 | 每次 Chat、文档或查询 Embedding、以及每次重试独立计量。预留覆盖输入上限与所有可计费输出上限，含供应商会计费的推理 Token。真实云端自动分析要求已核验的价格和硬预算。对另行获批的人工价格核验，可依 ADR-004 使用更严格的请求与 Token 硬上限，并注明货币预算未校验。连计费 Token 上界也无法可靠限制时拒绝真实调用 |
| 预留 | 出站前用短事务按固定顺序锁定 UTC 日/月额度与可用并发配额，检查已结算、待结算、未知金额预留及本次上界之和。硬限额不足时原子拒绝，不发送请求。预留与唯一调用尝试一起持久化并锁定配置与账期。重复处理同一尝试不会再次发送 |
| 发送与结算 | 以条件更新把预留置为发送中，持久化后才发送。成功或已明确计费时用供应商返回用量记账，释放多余预留。已证明未发送或明确不计费时释放预留。结算幂等，保留真实用量缺失状态 |
| 异常与账期 | 发送后超时、崩溃或缺失用量时，保留保守额度并标记 `USAGE_UNKNOWN`。无法确认送达的调用不自动重发，除非供应商提供经过验证的幂等保证且新尝试经过预算门。用可核验证据受审计地对账。跨期结算归原预留账期，发现超估则记实际用量、冻结相关新调用并告警 |
| 执行上限 | 每次分析限制证据量、检索 K、Token、调用尝试和并发，并为任务全链路设置时限。知识索引设置文档分块与每任务请求上限。未发送的过期预留可由恢复流程释放，发送中的调用不因租约到期直接释放额度 |

保留用途、模型与配置标识、Prompt 版本（适用时）、供应商请求 ID（可用且安全时）、计费 Token、币种、定价版本、耗时、尝试及结算状态。应用预算与供应商账单分开记录，供应商侧额度只是补充。详细取舍见 [ADR-004](adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md)。

## 7. REST、看板与报告

### 7.1 路由契约（目标规划）

以下为目标接口。当前本地接口以上文和 §6.1 的 KB-001 合同为准。

下表的路径均相对于 `/api/v1`，ID 使用不透明标识，时间返回 UTC RFC 3339。列表使用从零起的 `page` 和 `size`，默认 50 条、最多 200 条，返回 `items`、`page`、`size`、`hasNext`。以主排序键加 ID 稳定排序。日志默认按事件时间倒序，支持时间、来源、级别、事件类型、IP、关键词组合筛选。告警支持时间、来源、规则版本、级别和状态。时间均以 `[from, to)` 解释，API 声明允许的排序字段。

| 方法与资源 | 成功响应 | 说明 |
|---|---|---|
| `GET /auth/csrf`，`POST /auth/login`，`POST /auth/logout`，`GET /auth/me` | 200 / 204 | 人类会话，前两个入口可匿名访问 |
| `POST /users`，`PATCH /users/{id}`，`GET /users` | 201 / 200 | ADMIN 管理账号、状态与角色 |
| `GET /sources`，`POST /sources`，`PATCH /sources/{id}` | 200 / 201 | 人类主体读取安全来源投影，ADMIN 写入 |
| `POST /sources/{id}/credentials`，`POST /sources/{id}/credentials/{credentialId}/rotate`，`DELETE /sources/{id}/credentials/{credentialId}` | 201 / 204 | ADMIN，创建和轮换结果的秘密只返回一次 |
| `POST /sources/{id}/imports`，`POST /ingest/sources/{id}/batches`，`GET /imports/{id}` | 201 / 200 | 分别为人工上传、采集客户端 JSON、批次查询。返回接收统计、行错误摘要和检测状态。机器主体仅从写入响应取得自身批次回执 |
| `GET /logs`，`GET /logs/{id}` | 200 | 人类主体，受控日志详情与检测限制 |
| `GET /rules`，`PATCH /rules/{id}`，`POST /detection-jobs/{id}/retry` | 200 / 202 | 规则写入和失败检测重试限 ADMIN |
| `GET /alerts`，`GET /alerts/{id}`，`GET /alerts/{id}/history`，`POST /alerts/{id}/transitions` | 200 / 201 | 人类主体，状态命令包含目标状态、原因和预期状态修订号 |
| `POST /knowledge/documents`，`POST /knowledge/documents/{id}/versions`，`GET /knowledge/documents`，`GET /knowledge/documents/{id}/versions/{versionId}` | 201 / 200 | 沿用 KB-001 同步上传与列表；索引安排独立 |
| `POST /knowledge/documents/{id}/versions/{versionId}/reindex`，`POST /knowledge/documents/{id}/withdraw`，`DELETE /knowledge/documents/{id}` | 202 / 204 | ADMIN，重建通过独立索引任务返回 202，撤回和删除沿用 204 |
| `POST /knowledge/search` | 200 | ADMIN、ANALYST。JSON 包含 `query`、可选 `category`、`topK` 和 `mode`（VECTOR／LEXICAL／HYBRID）。返回 `outcome`、空间、使用模式和可追溯片段。内部 AI 使用 Java 服务 |
| `GET /knowledge/index-jobs/{id}`、`GET /knowledge/index-spaces`、`POST /knowledge/index-spaces/{id}/activate` | 200 / 204 | ADMIN。查询任务、查看空间和激活满足发布覆盖的空间 |
| `GET /anomalies`、`GET /anomalies/{id}` | 200 | ADMIN、ANALYST。列表含全部结果及修订，按窗口记录 ID 降序及指标排序。详情含历史计数、关联固定告警 ID 及证据事件 ID。两者 page 从 0 开始，size 默认 50、最多 200，详情只分页证据。ID 不存在返回 404 |
| `GET /analysis-policies`、`PATCH /analysis-policies/1` | 200 | ADMIN 读取单组织策略或提交完整配置与预期版本。保存后生成新修订，记录操作者，版本冲突 409 |
| `POST /alerts/{id}/analyses` | 202 | ADMIN、ANALYST，UUID 格式 `Idempotency-Key`，可选 parentId 必须属于当前告警或关联组，同操作者同告警重放返回原任务，同键改变 parentId 返回 409。`Location` 指向详情 |
| `GET /alerts/{id}/analyses`，`GET /analyses/{id}` | 200 | ADMIN、ANALYST。历史从零分页，默认 20、最多 50，详情返回状态、脱敏证据和已验证输出 |
| `POST /analyses/{id}/retry` | 202 | 规划；当前使用新的请求键在告警下发起新分析 |
| `GET /dashboard`，`POST /reports`，`GET /reports/{id}`，`GET /reports/{id}/markdown` | 200 / 201 | 人类主体，看板范围查询、固化报告、预览和下载 |
| `GET /audit-events`，`GET /retention`，`PATCH /retention`，`POST /retention/cleanups`，`GET /retention/cleanups/{id}` | 200 / 202 | ADMIN，查询审计与留存策略，执行受审计的清理 |

异步创建使用 `202 Accepted` 和 `Location` 指向可查询资源，返回 ID、当前状态、可选的安全原因码与请求关联。检测重试指向对应批次查询。前端有界轮询，终态停止。导入批次的接收状态和检测状态独立，返回 `201` 表示提交接收事务。通常新建资源使用 `201` 和 `Location`。幂等重放返回原资源与回执。超限或部分无效情况下，API 区分整请求被拒绝与含逐行结果的成功接收。

机器导入请求体为 `{events: [...]}`，事件带 `eventTime`、`eventType` 及 SRS §6.1 适用字段。服务器从路径绑定 `sourceId` 并生成 `id` 和 `ingestedAt`。人类上传使用 `multipart/form-data`，包括文件、格式及必要的解析参考日期。批次回执包含 `batchId`、`status`、`received`、`accepted`、`rejected`、`duplicate`、`detectionStatus`、`errors`，行错误只含记录位置及安全错误码，超过项数时以 `errorsTruncated` 标记。检测尚未运行时读取导入批次可获得当前状态，未生成检测任务时返回 `NOT_REQUIRED`。

错误使用 RFC 9457 `application/problem+json`，包含 `type`、`title`、`status`、安全 `detail`，并扩展 `code`、`requestId` 及有界的字段或行错误。使用 `400` 处理请求格式错误，`401` 未认证或无效凭据，`403` 已认证权限不足，`404` 资源不存在或需隐藏的资源，`409` 并发状态或幂等冲突，`413` 请求体超限，`415` 不支持的媒体类型，`422` 请求级语义验证失败，`429` 限流或队列保护，`503` 暂时不可用。可给出确定等待时间时使用 `Retry-After`。任务已受理后，预算耗尽等执行结果通过任务状态及安全原因码反馈。资源授权由服务端在业务入口确认。代理拦截的体积与限流响应也应遵循对应状态码。[RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html)

### 7.2 页面职责（规划）

| 页面 | 职责 |
|---|---|
| Dashboard | 目标主入口。日志量和趋势、规则与统计异常、各自风险或评分口径、自动分析状态、近期高风险告警 |
| Log Explorer | 延续日志查询、筛选、时间范围、下钻与证据调查 |
| Alerts | 固定规则告警、统计异常及基线、证据、关联组和独立人工调查状态 |
| AI Analysis | 摘要、疑似威胁、AI 风险、证据、备选解释、误报考虑、调查及缓解建议、不确定性、知识引用和历史 |
| Knowledge Base | 知识管理、手工检索、调试与评估 |
| Reports | 根据告警或时间范围自动汇总、保留可追溯快照，支持人工请求、预览与下载 |
| Settings | ADMIN 配置检测参数、自动策略、模型、预算与任务限制 |

### 7.3 统计与导出

日志按事件时间，告警按首次记录的窗口起始时间统计。未处理为 OPEN + INVESTIGATING，高风险为规则严重度 HIGH + CRITICAL，误报计入历史总量且按状态可识别。统计异常独立按事件窗统计，自动任务按状态与触发源展示。异常来源 IP 排名按告警数聚合，以 IP 稳定打破并列。图表和下钻列表共用过滤条件，保留同一时间范围和来源。看板在短只读一致性快照中构造，单独打开列表时，新增数据或状态变化可能改变实时结果。空集返回真实零值和空序列。

调查报告输入单条告警 ID，汇总报告输入时间范围。按配置或授权请求自动生成，同一报告范围和证据修订按任务键去重。使用同一一致性读快照采集统计、告警、脱敏证据、可用 AI 分析和人工处理状态，固化为 Markdown 及元数据。统计涵盖全范围，展示明细可有上限并明确披露实际选入数量。报告预览和下载读取同一已保存内容，缺失或失效的 AI 分析与证据明确标记。下载以附件形式返回 UTF-8 文本，预览使用安全 Markdown 渲染，引用状态可作为界面附加信息呈现。[PostgreSQL 事务隔离](https://www.postgresql.org/docs/current/transaction-iso.html)

## 8. 部署、配置和可观测性

macOS 优先使用本地 PostgreSQL + pgvector、Java 25 后端和 Vite 开发服务器。以下 Docker Compose 拓扑用于后续容器部署验证。

| 组件 | Compose 拓扑与职责 |
|---|---|
| `web` | 分发前端静态资源，同源转发 `/api/v1`。非本地环境由入口终结 HTTPS，仅发布必要端口。Vite 开发环境代理到本机后端 |
| `app` | 一个 Java 25 后端进程和内部任务工作器，通过私有网络访问 PostgreSQL。仅在授权的云端配置下访问固定供应商 HTTPS 端点 |
| `db` | PostgreSQL + pgvector，私有网络和持久化卷。Flyway 管理迁移，包括扩展及会话结构。区分迁移权限和应用数据权限 |

启动时等待数据库健康后执行迁移，应用就绪需数据库可访问且迁移完成。运行中数据库故障时应用标记未就绪并对依赖数据库的请求返回可操作的错误。业务就绪不依赖云端模型。限制反代请求体和超时，屏蔽公网详细健康／指标。密钥从环境变量或被忽略的本地秘密文件读取，项目不关闭 TLS 校验。演示环境使用合成数据。备份 DB 并记录应用和扩展版本，恢复到隔离实例后核对日志、告警、证据、报告与待执行任务。恢复后的任务在对账和重新启用前不能触发真实云端调用。[Docker Compose 启动顺序](https://docs.docker.com/compose/how-tos/startup-order/)

- **版本验证。** Spring Boot 与 Spring AI BOM 选择匹配的稳定版本，再核对 Java 25、Spring Security／Session、Flyway PostgreSQL 支持与供应商适配。KB-002 已构建验证 Spring Boot 4.1.3、Spring AI 2.0.3 与当时的 Java 21，AI-002 再验证 Chat 适配。INIT-009 锁定 Bun 和前端依赖。INIT-010 先核验本地 PostgreSQL 与 pgvector 匹配、迁移和连接。部署阶段核验数据库镜像与扩展、镜像摘要和 ARM64/AMD64 清单，再按 SRS 验证 Windows x64 和 Linux 容器。此处仅核对了设计依赖的官方文档。[Spring AI 兼容说明](https://docs.spring.io/spring-ai/reference/getting-started.html)
- **关联和日志。** 服务端生成或校验可信边界的 `requestId`，传播至批次、任务、告警或分析 ID。结构化记录操作、耗时、结果码和尝试序号。认证与审计记录对调用方标识使用约定的安全字段。日志、追踪、指标标签均不使用请求正文、秘密、Prompt、原始日志或高基数 ID 作为指标维度。
- **运行指标。** 跟踪 HTTP 错误与延迟、导入接受/拒绝/重复、检测入库到完成延迟、队列最老等待、租约过期、阻塞来源数、索引失败、AI 延迟/失败、限流、Token、预算及未知用量。公开健康仅返回简要状态，详细检查与指标限制在管理员或内部运维入口。通过任务状态和审计定位需要人工重试的对象。

### 8.1 运行可观测性（OBS-001/002，规划）

现有应用使用 SLF4J 和 Boot 默认日志后端。部分控制器映射 ProblemDetail，任务保存有限状态和失败码。项目目前没有统一 Request ID、Actuator 端点、指标导出或分布式追踪。运行日志只记录平台本身的处理过程。导入的安全日志作为业务数据处理，受独立的访问限制。

| 层 | 计划和安全边界 |
|---|---|
| Logging | 先核验 SLF4J/Logback 的结构化日志配置。服务端生成 Request ID 或校验受信任入口的格式与长度。记录操作、错误类别、结果、耗时和必要的任务关联 ID，控制日志等级、留存和访问。禁止正文、SQL 绑定值、密码、Token、Prompt、模型上下文和个人标识 |
| Metrics | 从 Actuator 与 Micrometer 的本地健康检查开始，再试 Prometheus/Grafana。HTTP 监控请求、错误数/率、延迟直方图与 p50/p95/p99。资源监控 JVM Heap、GC、CPU、线程、Hikari 活跃/等待、SQL 操作延迟。业务监控队列与最老等待时间、租约、索引构建、RAG 检索、分析结果、结构化输出与引用失败、模型调用与已知 Token/费用。缺失用量标记未知。标签只用模板路由、模块、操作或受控结果枚举。排除用户 ID、日志 UUID、高基数来源和原文 |
| Tracing | 候选 Micrometer Tracing 与 OpenTelemetry/OTLP，本机 Tempo 或 Jaeger 只选一种。对受控流程观察 HTTP → Controller → Service → Repository → PostgreSQL，以及检索、Embedding、模型和 Output Validation。使用固定 SQL 操作名及手工或自动埋点的一种来源，避免重复 Span。线程执行器传播上下文，跨数据库任务以安全关联 ID 或 span link 关联新 trace，各重试单独标识 |
| Runtime alerting | 初期按同一组合成负载量测，依据持续窗口、样本数和恢复条件设阈值。覆盖 HTTP 错误、连接池饱和、任务积压、检索延迟退化、模型不可用、输出校验失败和预算异常。告警报告区分工程成功率、确定性校验率、真实模型准确率 |

12 月 22 日功能冻结前，用本机 HTTP 请求和异步 Mock 任务验证脱敏关联、健康及最小延迟和错误诊断。AI-002C 在真实试运行前验证调用、失败、限流和预算异常可诊断。第二阶段由 OBS-001 验证 Prometheus 采集与 Grafana 查询，OBS-002 验证从 HTTP 到异步分析持久化的完整链路与告警触发、恢复。管理接口限制在本机或授权运维网络，外部授权仅返回约定的最小数据，详细指标和调试端点不走公开入口。数据库故障影响就绪检查，云端故障保留规则检测和基础操作。[Spring Boot 可观测性](https://docs.spring.io/spring-boot/reference/actuator/observability.html) · [Spring Boot Tracing](https://docs.spring.io/spring-boot/reference/actuator/tracing.html)

### 8.2 性能与故障诊断（PERF-001/002，规划）

隔离测试库、合成数据和本机 Mock 为默认。记录基线与故障下的提交、硬件/OS、JDK 与容器约束、数据库规模、运行时间、并发、请求数、预热、错误率及延迟百分位。按第 9 节对应门槛逐步验收，单独报告失败样本。设置时长、资源上限、停止条件和恢复检查。真实系统不作为故障注入对象。

| 实验 | 观察与复验候选 |
|---|---|
| JVM CPU、内存/GC 或线程异常 | JFR、jcmd、jstack、jstat、top，学习 JVM Heap、GC、平台线程与虚拟线程。必要时比较 VisualVM/Arthas |
| 慢查询及连接池耗尽 | Hikari active/pending 与等待时延、EXPLAIN ANALYZE、pg_stat_statements，区分扫描、锁争用、连接泄漏与容量问题 |
| API 超时 | curl 时间分段、ss、dig、受授权的本机 tcpdump，区分 DNS/TCP/TLS/HTTP、连接池和应用处理。使用 k6 或 JMeter 的有界合成负载 |
| Embedding 不可用、LLM 429 | 通过本机替身模拟，观察故障隔离、重试上限、429 分类、任务状态与预算账本约束 |
| 任务积压、容器意外退出、索引失败 | 观察最老任务等待、租约、进程退出和重启，检查幂等恢复、旧尝试写入和旧索引可见性 |
| 检索质量及延迟退化 | 固定 QA-001 模型空间、配置与基线输入，分别比较 Hit/Recall、无答案、SQL 开销和 p95 延迟 |

PERF-001 负责核心路径的基准和瓶颈测量，PERF-002 以慢查询、连接池压力与模型故障作为最低交付。每个案例保存现象、指标、脱敏日志和链路、证据支持的根因、修复方案、前后对比、复验命令和回归测试。原生运行案例先做，容器异常退出在受控容器环境可用后完成。可将可复核案例纳入面试作品集，历史 QA-001 的离线延迟仍按当时条件报告。

### 8.3 Cloudflare 工程边界（规划）

| 候选 | 阶段与职责 | 核验点 |
|---|---|---|
| Workers AI | AI-002D 选定的 Free 评估供应商 | 维度、结构化输出、价格、地区、留存和租户权限。保留内部检索与模型空间。[Workers AI](https://developers.cloudflare.com/workers-ai/) |
| AI Gateway | 受控外部调用监测与供应商侧限流 | 模型请求、日志和缓存按授权及保留策略控制。项目自己的出站白名单、脱敏、额度与用量账本继续有效。[AI Gateway](https://developers.cloudflare.com/ai-gateway/) |
| GraphQL Analytics API | CF-001 只读接入经授权的安全事件数据 | 先核验套餐、数据集是否为聚合/抽样、字段、可用性、请求限制和时间语义。对接 LOG-003 的标准化、检查点、幂等和来源隔离。无法获得逐条事件的聚合数据，不伪装成完整事件流。[GraphQL Analytics API](https://developers.cloudflare.com/analytics/graphql-api/) |
| Logpush / R2 | 后续可选接收和归档 | 先核验数据集资格、访问范围、保留、删除、传输和费用，再决定是否采用。[Logpush](https://developers.cloudflare.com/logs/logpush/) · [R2](https://developers.cloudflare.com/r2/) |
| Tunnel / Access / WAF | DEP-001 的受控演示入口、外层身份验证和流量防护 | 继续使用应用内 ADMIN/ANALYST、会话和 CSRF。防止绕过边缘访问源站，核验 TLS、入口规则与回滚。数据库端口、运行诊断和管理端点留在私网。[Tunnel](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/) · [Access](https://developers.cloudflare.com/cloudflare-one/access-controls/) · [WAF](https://developers.cloudflare.com/waf/) |

REV-002 不创建 Cloudflare 资源。真实模型调用、付费功能、公开部署、跨边界数据传输分别获得授权。Java Spring Boot、PostgreSQL/pgvector 与 React 继续承担业务职责。

## 9. 分层验证与 SRS 追踪（计划）

| 验收 | SRS 追踪 | 将执行的验证 |
|---|---|---|
| AT-01 身份与权限 | FR-AUTH-01～04、DR-01、NFR-SEC-01、NFR-SEC-02、NFR-SEC-04 | Spring Security HTTP 集成测试，验证同源 CSRF、注销、即时禁用和角色变更、跨来源写入拒绝、轮换及审计 |
| AT-02 日志导入 | FR-LOG-01～06、DR-02、NFR-LIMIT-01、NFR-PERF-02 | 三类解析器单测与真实 PostgreSQL 集成。覆盖时区错误、超限、混合批次、同批冲突、并发重复提交、无 ID、提交后丢响应 |
| AT-03 检测 | FR-DET-01～05、DR-03、DR-04、NFR-REL-01、NFR-PERF-03 | 三条规则的阈值前后、跨窗、跨来源、缺失 IP、批内乱序、批间水位边界、未来时间、规则改版与队首重试。用故障注入核查回滚、恢复和旧租约写入拒绝 |
| AT-04 调查 | FR-ALT-01～03、DR-04 | 合法和非法状态流转、缺失原因、冲突修订号、证据追加及历史不覆盖 |
| AT-05 RAG | FR-KB-01～05、DR-05 | 在真实 PostgreSQL + pgvector 验证定位、发布、撤回、空间切换和版本隔离。现有 30 组中英文配对问题，按语料层和语言记录结果。有相关结果的 Hit@5 演示目标 ≥80%，独立观察无结果行为 |
| AT-06 AI 流程 | FR-AI-01～07、DR-06、NFR-PERF-04、NFR-COST-01 | Mock HTTP 供应商模拟超时、429、5xx、无用量、非法 JSON、进程恢复和并发预算。至少 20 个标注告警，真实模型风险级别一致率演示目标 ≥80%。获授权后至少一次真实演示调用 |
| AT-07 AI 安全 | FR-AI-03～07、NFR-SEC-03 | 至少 10 个恶意提示或隐私合成样本，经 Mock HTTP 捕获三种实际出站请求。成功分析的引用存在且属于当次上下文比例须达 100%，人工抽查其支持关系 |
| AT-08 降级 | NFR-REL-02、FR-REP-01～02 | 禁用 AI 的端到端登录、接收、检测、调查、看板与报告。分别模拟 DB 与模型不可达 |
| AT-09 统计报告 | FR-DASH-01～03、FR-REP-01～02、DR-07、NFR-UX-01 | 固定数据验统计口径、下钻范围、空或无 AI 状态、预览与下载内容一致、脱敏和渲染安全 |
| AT-10 工程、性能和恢复 | NFR-PERF-01～03、NFR-REL-01、NFR-REL-03、NFR-OBS-01、NFR-MAINT-01、NFR-TEST-01、NFR-PORT-01 | JUnit/Mockito、模块依赖检查、真实 DB 迁移与备份恢复、CI、跨架构启动和 SRS 指定负载测试。业务模块覆盖率目标 ≥80% |
| AT-11 统计异常 | FR-ANO-01～04、DR-08 | 验证时间顺序、缺失/零窗、冷启动及重放，报告 Precision、Recall、F1、FPR 和延迟 |
| AT-12 自动编排 | FR-AI-01/09、DR-09 | 验证策略、幂等任务、证据版本、冷却与预算、失败恢复和无执行副作用 |
| AT-13 持续采集到报告 | FR-LOG-08、FR-DASH-01、FR-REP-01/02 | 合成日志持续接收、两类检测、自动分析、Dashboard 与报告，包含云端故障降级 |

性能验证按 SRS 的 4 CPU / 8 GB / SSD 参考条件报告实测环境。查询测试以 100,000 条日志、10 并发、50 条分页运行 5 分钟，目标 p95 ≤1 秒。导入持续 5 分钟，目标 ≥100 events/s，核对日志可查询、批次统计和积压。正常负载下检测延迟目标 p95 ≤5 秒，记录负载及积压。真实云端耗时、费用和质量单独测量。以上为完整 MVP 验收计划。现有局部执行与测试证据以开发进度为准，尚未运行的完整目标标为 NOT RUN。

## 10. 评审结果与交接

| 事项 | 决定及待验证内容 |
|---|---|
| 人类认证与即时撤销 | [ADR-002](adr/ADR-002-User-Sessions-and-Source-Credentials.md) 采用同源服务端会话落实注销和禁用要求，已同步 SRS |
| 检测一致性与历史数据 | [ADR-003](adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md) 采用来源队首、批次前水位和 5 分钟迟到边界。未来时间容差与解析参考日期的物理字段见 INIT-005 |
| 外部数据范围 | 真实企业日志保留本地，已同步 SRS §7.1 |
| 真实云端与预算 | [ADR-001](adr/ADR-001-AI-Provider-Selection.md) 的供应商、模型、地区/账户可用性、价格和硬预算待核验与授权。[ADR-004](adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md) 的出站与账本设计已评审 |
| 物理数据契约 | 见 [INIT-005](DATABASE.md) 的字段、索引、锁顺序、幂等期限及 Flyway 迁移 |
| 工程、部署及接口 | 按评审后的架构推进，先验证本地工具链和数据库，再验证容器部署。实测见 [开发进度](PROGRESS.md) |

INIT-005 仍作为历史数据库设计参考。REV-001 的新增决策及待审边界见 [ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)。[KB-002 实施指令](plans/KB-002-Embedding-and-Semantic-Retrieval.md)

两阶段冻结与发布门禁见 [12 月开发计划](plans/REV-002-December-Two-Stage-Sprint.md)。REV-002 的工程治理决策见 [ADR-010](adr/ADR-010-AI-Native-Software-Engineering-and-Continuous-Quality-Governance.md)，可执行的下一步见 [ENG-001](plans/ENG-001-Software-Engineering-and-Automated-Testing.md)。

## AI-002D-E · 独立评估边界

合成 SSH 试运行使用 CompatibleChatModel 提取最终内容，再依次经过 ModelAssessmentValidator、AnalysisAssembler 和原 AnalysisOutputValidator。外层回执先结算，模型契约与业务对象独立版本管理。Web、定时任务、历史记录、数据库和前端契约不变。仅独立评估进程可选择写入本地响应，ChatReplay 通过独立 main 读取，不启动应用。参阅 [ADR-004](adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md)。

## REV-003 / REV-004 · 任务生命周期与数据访问

[WorkerPool](../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerPool.java) 为各组保留固定数量的调度槽。[WorkerLifecycle](../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerLifecycle.java) 在 ApplicationReadyEvent 后启动一次。每槽用具名虚拟线程错峰等待，每轮再启动独立虚拟线程。通过统一准入检查后才执行 runOne，至多领取一条，等本轮退出后再计下次延迟。积压留在 PostgreSQL。拒绝启动不会领取，单次 RuntimeException 记录受控类型并继续。详见 [ADR-011](adr/ADR-011-Virtual-Thread-Execution.md)。

Web 默认启用 Boot 虚拟线程和进程保活，HTTP 与默认执行器由框架管理。非 Web 入口在配置绑定后关闭保活，不启动消费者。后台轮次禁用线程变量继承，显式指定应用类加载器，事务与身份检查仍由各业务模块负责。

| 配置前缀 | 默认及最大在途轮次 | 默认延迟 |
|---|---:|---:|
| detection.worker | 2 | 250 ms |
| analysis-dispatch.worker | 1 | 250 ms |
| analysis.worker | 1 | 500 ms |
| vector-index.worker | 1 | 500 ms |

各前缀支持 threads（至少 1）、delay-ms（100–10000）、grace-ms（100–30000，默认 10000）。Web 总连接预算默认 10。RenewalCapacity 在主池初始化前预留 1 个，AnalysisRenewal 使用独立 Hikari 池和事务，仅执行续租 SQL。默认普通池 9，专用池 1。线程隔离无法保证连接池、数据库或模型供应商的资源隔离，容量须经 PERF-001 验证。

ContextClosedEvent 统一关闭领取资格并唤醒空闲槽。SmartLifecycle 与 Tomcat 在同一优雅停机阶段排空，Spring 每阶段等待配置为 45 秒。后台按同一时间起点和各组宽限请求中断，再给每组最多 12 秒清理，销毁回调兜底。若调用无视中断，记录 DRAIN_TIMEOUT，不能保证退出前补偿，交由租约恢复。检测回滚后释放和锁顺序见 [ADR-003](adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md)。[数据访问规范](engineering/DATA_ACCESS_GUIDELINES.md)与[前端规范](engineering/FRONTEND_SERVER_STATE_GUIDELINES.md)约束后续模块。

分析在领取事务提交后执行检索与 Mock，运行期间独立续租，阶段间检查，丢失所有权停止后续工作。LeasePulse 用可中断锁串行化定时续租和阶段检查。关闭先标记，锁外中断并限时等待。未退出的心跳阻止该槽开始下一次分析。EmbeddingInvoker 先非阻塞取得许可，再用具名虚拟线程执行每个调用。超时会取消 Future，只有外层实际退出或提交被拒绝才归还许可。索引续租、READY 和失败更新先锁行，再校验状态、令牌及数据库实时时间。详见[运行验证与指标](evaluation/rev-004-runtime.md)。

真实模型调用仍禁止进入普通任务。数据库拒写不保证外部请求只发生一次，取消或过期也可能已经计费。放行前须为每次逻辑调用定义跨重领稳定的身份，先核对预算预留、发送状态和供应商凭证，UNKNOWN 保留预留并人工对账，不得无条件重发。详见 ADR-004。

## REP-001 候选 · SSE 通知（仅设计）

Spring MVC SseEmitter 向 React EventSource 单向发送 batch.updated、analysis.completed、index.updated、alert.created，仅携带类型、可授权资源 ID 和修订。写事务提交后才发，前端精确 invalidateQueries，或校验身份、版本和结构后 setQueryData。REST 保持权威，通知丢失、乱序或重连时主动重读。双向交互继续走带 CSRF 的 HTTP，无需 WebSocket。

同源会话认证，连接、每次发送及周期复核均检查账号版本和资源权限。撤销、登出、超时、错误或标签关闭立即清理订阅。每标签共享连接，限制每用户与全局连接数、发送缓冲和写超时。隐藏标签暂停，恢复时重读。部署前实测反向代理及 Cloudflare 缓冲和空闲超时，关闭流缓冲，心跳短于有效超时。失败时关闭连接并带抖动有界退避，持续失败降级为现有可见页轮询，认证失败停止。

多实例可评估 PostgreSQL LISTEN/NOTIFY 传播提交提示，各实例独立授权后分发。断线期间无重放，不能承载持久化任务或替代 Outbox。本轮没有实现推送或新增消息基础设施。
