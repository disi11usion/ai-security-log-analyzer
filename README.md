# AI Security Log Analyzer

> **AI-Powered Automated Security Log Analysis Platform** · AI 驱动的自动化安全日志分析平台

面向小规模安全运营、AI 原生软件工程学习和作品展示。目标是持续接收日志，通过确定性规则与 Java Z-Score 发现异常，自动收集证据、检索相关知识、调用受控的外部 LLM，并生成可追溯分析和报告。人工调查和状态处置由授权人员负责。项目覆盖有限的检测场景，不能替代生产级商业 SIEM。

**当前可运行。** 本地认证、合成 SSH/Nginx 导入、三条固定窗口规则、证据分页、日志查询、知识文档版本与分块。开发环境使用 Java 25、Spring Boot 4.2 和 Spring AI 2.1，并通过 JdbcClient 与 Flyway 使用 PostgreSQL。前端使用 React/Vite。

**当前进度。** QA-001 已交付混合检索、窗口证据统计与结构化引用校验，继续支持本地 Mock 分析。REV-002 把架构审查、可重复测试与运行质量纳入交付目标。[ENG-001](docs/learning/eng-001-core-checks.md) 已完成本地构建、隔离库烟测和分析租约验证，待评审。[ENG-002](docs/learning/eng-002-ci-baseline.md) 已通过[首次 GitHub Actions 验证](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/48937500288)。2026 年 12 月 22 日计划冻结核心闭环，12 月 29 日计划完成监控、性能、部署与发布验收。真实模型的外部调用仍需通过出站门禁并获得单独授权。知识库是分析基础设施，手工检索用于辅助调查。[架构](docs/ARCHITECTURE.md) · [两阶段开发计划](docs/plans/REV-002-December-Two-Stage-Sprint.md) · [开发进度](docs/PROGRESS.md#修订后的开发路线) · [KB-002 实施指令](docs/plans/KB-002-Embedding-and-Semantic-Retrieval.md)

## ANO-001 · 来源级统计检测

在 `backend` 目录运行 `./mvnw -Dtest=AnomalyReplayTest test`，用 30 个合成历史窗和 1 个当前窗复现 SSH 失败量、HTTP 请求量和 HTTP 4xx 量的评分。示例只需要 Java 25 和 Maven 依赖，无需数据库或模型凭据。[算法、结果与边界](docs/learning/ano-001a-z-score.md)

运行 `./mvnw verify` 后回到根目录，执行 `python3 backend/scripts/check-core.py`。其中 anomaly 套件在临时库写入合成覆盖证明，走真实的接收、异步检测、统计告警、证据和自动 Mock 分析路径。查看 `backend/target/core.txt` 的 ANO 行核对[留出评估](docs/evaluation/ano-001b.md)。告警中心会显示来源级告警的 Z 值、历史均值、样本标准差和修订号。

普通手动导入不会声明采集覆盖，因此默认只触发固定规则。ADMIN 和 ANALYST 可以读取 `GET /api/v1/anomalies` 和 `GET /api/v1/anomalies/{id}`。持续采集覆盖留给 LOG-003B。[集成与复现说明](docs/learning/ano-001b-statistical-detection.md)

## REV-004 · Java 25 并发运行

Web 默认开启虚拟线程和进程保活，非 Web 评估执行完自动退出。检测、自动调度、分析和向量索引每轮使用独立虚拟线程，并发上限仍为 2 / 1 / 1 / 1。Web 的 `spring.datasource.hikari.maximum-pool-size` 为总连接预算，默认 10，至少 2。启动前从中为分析续租保留 1 个，其余供普通业务使用。Embedding 在同一实例最多 4 个在途调用。

可用 `--runtime.metrics.log-enabled=true` 在本机按分钟查看聚合指标，默认不开放监控端点。关闭 `spring.threads.virtual.enabled` 只能切换 Boot 管理的执行路径。需要整体回退时先排空，恢复迁移前构建和连接配置，切勿清空队列。详见[迁移与回退](docs/adr/ADR-011-Virtual-Thread-Execution.md)、[本地验证](docs/evaluation/rev-004-runtime.md)和[学习笔记](docs/learning/rev-004-virtual-threads.md)。

## AI-003 · 本地自动分析

1. 以 ADMIN 登录，打开「AI 分析 → 配置策略」。自动分析默认关闭。勾选启用，选择触发规则和严重度，保存策略。
2. 在「告警中心 → 导入日志」使用 SSH 合成文本，换用新的来源名以便与旧数据隔离。等待检测完成后打开对应告警的 AI 分析。无需手动发起，页面会显示调度原因、自动任务、证据、摘要和有效引用。
3. 点击「重新分析」可生成保留原记录关联的人工分析。关闭策略后，原版本的待执行任务会失效，已完成历史仍可查看。不会追溯补跑关闭期间的告警。

自动任务默认使用本地 Mock。AI-004 新增独立的云端授权开关和共享日限额。默认每组冷却 300 秒，既有成员新增 5 次命中触发修订，自动尝试上限每分钟 10 次、UTC 每日 100 次。详见[设计和验证](docs/learning/ai-003-automatic-analysis.md)。

## REV-003 · 可靠性加固

已在隔离环境验证历史水位修复、停机恢复、检测与分析及索引独立运行、分析租约续期。历史告警和分析没有重算。批次状态改用 TanStack Query，自动跟踪最长 120 秒。暂停后点“重新读取状态”即可继续，无需再次导入。[验证结果和待决事项](docs/plans/REV-003-Reliability-Hardening.md) · [中文学习笔记](docs/learning/rev-003-reliability-hardening.md)

## LOG-003A · 异步检测

首次启动会应用至 V017。已有数据库请先停写，在副本进行[水位影响分析与升级检查](docs/DATABASE.md)。合成 SSH JSON、SSH 文本和 Nginx 文本导入返回 HTTP 200 与批次回执。等待“检测完成”后查看告警。提交时发送 UUID 格式的 `Idempotency-Key`，网络故障时点击“重试原导入”复用原键和输入。重新发起一次导入会使用新键，缺少外部事件 ID 的文本会再次入库。

在“导入日志 → 批次查询”输入批次 ID 可恢复查询。本人或 ADMIN 可读取 `GET /api/v1/demo/batches/{id}`，仅 ADMIN 可带 CSRF 令牌向 `POST /api/v1/demo/batches/{id}/retry` 提交失败任务重试。日志查询保留待检测、迟到和未来时间事件。告警和分析证据只计入 COUNTED。详见[学习笔记](docs/learning/log-003a-detection-queue.md)。

## AI-002D-E · 合成 SSH 分析与本地回放

GLM v3 只生成十个判断与引用字段，Java 组装事实后再次严格校验原有 11 字段结果。[单次真实合成分析和离线回放](docs/evaluation/ai-002d-stage-b.md)均通过。[Stage C 六例评估](docs/evaluation/ai-002d-stage-c.md)的结构校验全部通过，但模型评级在频度和采样对照中不一致，继续由规则决定告警优先级。调试保存默认关闭，原始响应不得提交或上传。[本地回放、权限与保留期](docs/AI-002D-CLOUDFLARE.md) · [学习笔记](docs/learning/ai-002d-deterministic-assembly.md)

## AI-002D · Workers AI Free 受控评估

首选 Cloudflare Workers AI 的 BGE-M3 和 GLM-4.7-Flash。默认 Web 应用和异步任务仍使用本机 Mock。V011 增加未激活的 1024 维空间和独立额度账本。[AI-004 操作说明](docs/learning/ai-004-cloud-analysis.md)介绍管理员如何选择 GLM、按需 BGE-M3 和自动策略。V018 将业务云端分析限制为每个 UTC 日手动与自动合计 10 次。独立评估沿用 V011，凭据本身不会开启业务出站。普通开发和 CI 无需 Cloudflare 凭据。

在 backend 执行 `./mvnw -B -ntp -Pcoverage verify`，随后在仓库根目录执行 `python3 backend/scripts/check-core.py`。后者使用打包的 JAR 和同次编译的测试类，自动验证本机 HTTP 合同、升级与跨进程预留。禁止把 API Token 写入项目配置、前端或报告。

[配置、计价和授权清单](docs/AI-002D-CLOUDFLARE.md) · [模型评估模板](docs/evaluation/ai-002d-template.md) · [学习笔记](docs/learning/ai-002d-cloudflare.md)

## 本地运行

准备 Java 25、本机 PostgreSQL 19.x 和 pgvector 1.x。使用项目 Maven Wrapper（Maven 3.9.11），前端使用 Bun ^1.4.5，运行集成测试还需要 Python ^3.15.2。版本范围及验证方法见 [ENG-002](docs/learning/eng-002-ci-baseline.md)。首次使用时创建一个空的 `security_log_analyzer` 数据库，并将 [backend/.env.example](backend/.env.example) 复制到 Git 忽略的 `backend/.env`。填写本机 PostgreSQL 的连接配置。首次启动时，在同一个 `backend/.env` 中填写 `AUTH_BOOTSTRAP_USERNAME` 和 `AUTH_BOOTSTRAP_PASSWORD` 创建本地管理员。密码要求 6–36 个 UTF-8 字节，建议将文件权限设为 `0600`。

```bash
cd backend
./mvnw -v
./mvnw spring-boot:run
```

IDEA 的项目 SDK、Maven Runner JRE 和后端启动配置统一选择 JDK 25。终端执行 `./mvnw -v` 时应显示 Java 25。若显示其他版本，将 `JAVA_HOME` 指向本机的 JDK 25 安装目录。

Spring Boot 从项目根目录或 `backend/` 启动时都会读取 `.env`，配置值不加引号。`SERVER_ADDRESS` 是后端的监听地址，本地演示使用 `127.0.0.1`。`DATABASE_URL` 是 JDBC 地址，`DATABASE_USERNAME` 和 `DATABASE_PASSWORD` 用于数据库认证。启动时 Flyway 应用迁移并启用 `vector` 扩展。若迁移账号无权创建该扩展，由数据库管理员在项目库预先启用。

启动成功并完成首次登录后，可以从 `backend/.env` 移除两个 `AUTH_BOOTSTRAP_*` 配置。数据库保存 BCrypt 哈希。重复启动不会覆盖同名账号的密码或角色。

### 项目目录中的 PostgreSQL（macOS 可选）

已迁移的工作区使用 `127.0.0.1:15432/security_log_analyzer`，数据在 `.local/postgres/data/`，日志在 `.local/postgres/logs/postgres.log`。机器重启后，在仓库根目录启动数据库，再用 IDEA 或 Maven 启动后端。

```bash
./scripts/db.sh start
./scripts/db.sh status
./scripts/db.sh backup   # 写入 .local/backups/，输出文件路径
./scripts/db.sh stop     # 需要停库时先关闭后端
```

脚本只管理当前工作区已初始化的实例。首次新建、认证和恢复见[本地 PostgreSQL 说明](docs/learning/local-postgresql.md)。`backend/.env.example` 保留常规 5432 示例，使用项目实例时请在 `backend/.env` 中配置 15432。Git 忽略整个根目录 `.local/`，删除工作区或执行 `git clean -fdx` 会危及数据和同目录备份。重要备份请另存到项目外。

## 前端告警工作台

后端在 `127.0.0.1:8080` 启动后，在另一个终端运行：

```bash
cd frontend
bun install --frozen-lockfile
bun run dev
```

打开本机页面并用刚创建的账号登录。在告警页点击“导入日志”，在“示例样本”标签页选择“导入样本”，等待检测完成，再在告警行选择“调查”。在空库首次导入时预计新增 5 条事件并生成 1 条告警。再次导入同一批样本时预计新增 0 条、重复 5 条。Vite 默认将 `/api` 代理到本机后端，可用 `DEMO_BACKEND_URL` 覆盖后端地址。[告警工作台](http://127.0.0.1:5173)

在 `frontend/` 执行 `bun test` 可检查告警选择和耗时计算，执行 `bun run build` 可检查 TypeScript 并构建静态文件。

页面也支持导入原始 SSH 文本。在“导入日志”的“SSH 文本”标签页用“填入合成样本”观察有效记录、拒绝原因和告警证据。传统 syslog 时间需要日志来源的年份和时区。[SSH 文本导入学习笔记](docs/learning/ssh-text-ingestion.md)

## Nginx 日志导入

在告警页点击“导入日志”，切换到“Nginx 文本”标签页，填入合成样本并导入。示例预期入库 21 条、拒绝 1 条并生成一条 HTTP 4xx 告警。导入返回行号、拒绝原因、统计及前 10 条脱敏解析结果。API 为 `POST /api/v1/demo/sources/{sourceKey}/nginx-text`，请求体为 UTF-8 `text/plain`，每批最多 100 行、64 KiB，需登录并提交 CSRF Token。

只保存源 IP、UTC 时间、HTTP 方法、状态码和脱敏路径。比如 `/api/v1/users/42?token=demo` 保存为 `/api/v1/users/:redacted`，未知路由保存为 `/:redacted`。用户、查询串、Referer、User-Agent 和原始行均不入库。Combined 文本没有稳定事件 ID，用新键再次提交会重新入库。SSH JSON 仍按来源和外部事件 ID 去重。[Nginx 日志导入学习笔记](docs/learning/nginx-log-ingestion.md)

## 日志查询

在工作台点击“日志查询”，也可以打开 [Log Explorer](http://127.0.0.1:5173/logs)。筛选支持来源、源 IP、事件类型、HTTP 方法、状态码、脱敏路径及 UTC 时间范围。每页默认 50 条，最多 200 条。点击“详情”可以查看事件时间、接收时间及事件 ID。

后端接口位于 `/api/v1/demo`：

| 路径 | 用途 |
|---|---|
| `GET /logs` | 查询参数为 `sourceKey`、`sourceIp`、`eventType`、`httpMethod`、`httpStatus`、`requestPath`、`from`、`to`、`page`、`size`。页码从 0 开始，时间使用带偏移的 ISO 8601，范围为 `[from, to)` |
| `GET /logs/{id}` | 按 UUID 获取日志详情 |
| `GET /log-sources` | 获取日志来源列表 |

底层设计、索引和验收步骤见 [LOG-001 学习笔记](docs/learning/log-explorer.md)。

## 安全知识库

登录后打开“知识库”。管理员可导入严格 UTF-8 的 Markdown/TXT，填写标题、来源、许可和可见性。可直接试用仓库的八篇原创材料。上传成功后立即显示“已分块”，可查看历史版本、分块内容、Unicode 码点数及原文区间。[演示材料](datasets/knowledge/)

- 上传支持 `.md` 和 `.txt`，上限 256 KiB、100,000 个 Unicode 码点、512 块。默认分块上限 800 码点，连续分块最多重叠 100 码点。可通过 `knowledge.chunking.size` 和 `knowledge.chunking.overlap` 调整后续版本。
- 对同一文档上传重复内容时，返回已有版本。撤回、逻辑删除均保留历史。分析员可读取共享且未撤回或删除的文档与历史，管理员可查看所有历史。
- 知识库 API 位于 `/api/v1/knowledge/documents`。创建支持 multipart 字段 `title`、`source`、`license`、`visibility` 和 `file`，上传新版本只需 `file`。写入均需同源 CSRF 请求头。新文档和新版本返回 `201`，内容重复返回 `200`，撤回及逻辑删除返回 `204`。[完整 API 契约](docs/ARCHITECTURE.md#kb-001-本地知识文档与分块)

文档上传后为 `CHUNKED`。管理员在文档详情的最新版本上点击「构建检索索引」，等待索引发布，再在「检索知识片段」输入查询并按语料类别筛选。结果带正文章节、原文区间和版本来源。分析员可检索已发布的共享文档。JAR 启动时由 Flyway 应用 V007，已有文档也可按同一方式建立索引。

本地默认使用 256 维 Mock 词项向量验证检索流程。[AI-002A](docs/learning/ai-002a-bge-m3.md) 在隔离测试库通过回环 HTTP 替身验证 1024 维索引重建与切换，不需要云端凭据。Mock 不具备语义推理能力，真实云端模型及预算接入待授权。可通过 Spring 属性 `knowledge.embedding.enabled=false` 禁用向量检索与构建。[检索学习笔记](docs/learning/semantic-retrieval.md) · [知识库笔记](docs/learning/knowledge-base.md) · [分块笔记](docs/learning/text-chunking.md)

## QA-001 检索质量与证据增强

知识库支持向量、全文和混合检索，可选择 Top-K 和语料类别。混合模式使用 PostgreSQL 词项和现有 256 维 Mock 向量，辅以受控中英文词典。候选不足时可显示低相关性。新版由 Flyway 应用 V009，为已有分块回填全文索引。

告警分析展示完整可读窗口统计、代表性日志样本、可复核的已观察事实和待验证假设。质量结果请分开看本地检索、Mock 工程验证与待授权的真实 LLM 评价。[实验](docs/evaluation/qa-001-results.md) · [原理](docs/learning/hybrid-search.md)

## 本地 Mock 告警分析

默认模型仍为本地 Mock。构建后从仓库根目录运行 `python3 backend/scripts/check-core.py`，会在独立测试库使用无密钥的 [AI-002B Chat HTTP 替身](docs/learning/ai-002b-chat.md) 验证请求与分析结果。若 Chat 使用的知识已撤回，重新查询时会隐藏生成内容并保留原始告警证据。

登录后打开 [AI 分析](http://127.0.0.1:5173/analysis)。空库可直接点击「导入样本」，已有告警时可从下拉框选择。核对来源和窗口时间后点击「开始分析」。这会写入本地数据库，页面使用后端配置的模型，默认是 Mock。也可在告警中心选择「调查」→「开始分析」。

用 SSH 示例测试时，预期 5 条命中、3 条证据引用。展开「窗口统计与抽样」查看分布。总耗时从创建任务算到完成，包含排队。模型和提示词版本来自所选历史记录。[前端学习笔记](docs/learning/ui-002-mock-workspace.md)

任务完成后可核对规则严重度、Mock 风险评估、证据引用、候选知识和调查建议。「重新分析」会保留原记录并采集新的证据快照。管理员可先给共享知识文档建立索引，观察本次分析是否引用了对应的文档版本；没有可用知识时提供仅基于告警证据的结果。

新版后端启动时应用 V008。设置 Spring 属性 `analysis.mock.enabled=false` 可停用 Mock，任务状态会标记已跳过。该流程在本机运行，无需云端凭据。[Mock RAG 学习笔记](docs/learning/mock-rag-analysis.md)

## 认证接口与本地验收

认证接口位于 `/api/v1/auth`。浏览器通过同源代理请求 API。

| 路径 | 行为 |
|---|---|
| `GET /csrf` | 获取 `headerName` 和 `token`，支持匿名访问 |
| `POST /login` | 使用表单字段 `username`、`password` 及 CSRF 请求头，成功返回 204 |
| `GET /me` | 返回当前用户名和角色，未登录或会话已失效时返回 401 |
| `POST /logout` | 携带当前会话的 CSRF 请求头，销毁会话，成功返回 204 |
| `GET /admin/status` | 仅 ADMIN 可访问的只读角色检查，成功返回 204 |

`ADMIN` 与 `ANALYST` 都能导入和查询合成日志、查看告警证据。其他角色受到权限限制。已认证请求缺失有效 CSRF Token 时返回 403，匿名登录请求也必须携带 Token。登录后写请求需要获取新 Token。

### 内置检测规则

| 规则 | 触发条件 | 严重度 |
|---|---|---|
| RULE-SSH-001 | 5 分钟内至少 5 次 SSH 登录失败 | HIGH |
| RULE-HTTP-001 | 1 分钟内至少 120 次 HTTP 请求 | MEDIUM |
| RULE-HTTP-002 | 5 分钟内至少 20 次 HTTP 4xx 响应 | MEDIUM |

按来源和源 IP 分组，使用 UTC 固定窗口 `[start, end)`。窗口边界两侧的事件分别统计，可能漏掉跨边界聚集行为。新批次以批前来源水位判定，早于水位超过 5 分钟或超出接收时间 5 分钟的事件可查但不计入检测。允许范围内的快钟事件仍按原时间进入规则窗口，但它对来源水位的贡献最多到自身接收时间。一个 HTTP 事件可以同时作为两条规则的证据。

`GET /api/v1/demo/rules` 返回规则名称和严重度。`GET /api/v1/demo/alerts/{id}?page=0&size=100` 返回告警、该页证据和 `hasNext`，最多 200 条/页，可逐页查看完整证据。[检测模块学习笔记](docs/learning/detection-engine.md)

如需复验，将打包后端连接到新建的隔离数据库，用初始管理员启动。将同一组合成测试用户名和密码注入脚本进程的 `AUTH_TEST_USERNAME` 和 `AUTH_TEST_PASSWORD`，避免写入命令历史。每套脚本使用独立的空库。认证脚本会创建并修改测试账号，要求库名以 `auth_test_` 开头，且 `psql` 通过 `PGHOST`、`PGPORT` 和 `PGUSER` 连接到与后端相同的测试库。知识库测试要求空库名以 `auth_test_knowledge_` 开头，测试会在该库创建账号和事务回滚用的临时测试触发器。

```bash
python3 backend/scripts/check-auth.py --database auth_test_local
python3 backend/scripts/check-demo.py
python3 backend/scripts/check-ssh-text.py
python3 backend/scripts/check-log-explorer.py
python3 backend/scripts/check-nginx.py
python3 backend/scripts/check-knowledge.py --database auth_test_knowledge_local
```

当前仅支持本机合成数据演示。正式用户管理、机器采集凭据、登录限流和持久化认证审计仍待实现。[Spring Security 学习笔记](docs/learning/spring-security.md)

## 项目文档

- [v0.1.0 本地演示说明](docs/releases/v0.1.0.md)
- [开发进度](docs/PROGRESS.md)
- [当前数据库](docs/DATABASE.md)
- [架构与后续设计](docs/ARCHITECTURE.md)
- [长期需求草案](docs/REQUIREMENTS.md)
- [工程质量策略](docs/engineering/QUALITY_STRATEGY.md)与 [AI 协作开发流程](docs/engineering/AI_DEVELOPMENT_WORKFLOW.md)
- [ENG-001 实施指令](docs/plans/ENG-001-Software-Engineering-and-Automated-Testing.md)
