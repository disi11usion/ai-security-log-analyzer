# 开发进度

更新日期 2026-12-18

## 当前交付

**DB-LOCAL · DONE · 2026-12-18**　基于 dev `6485e66`，按负责人授权迁移 macOS 原生项目库。更新 `.gitignore`、`scripts/db.sh`、README 和[学习记录](learning/local-postgresql.md)，本机 `backend/.env` 与 IDEA 数据源改为 15432。项目外私有备份已用 `shasum -a 256 -c` 校验并实际恢复。新实例 pgvector 1.0.0，原库登记 0.8.7。按 V007、V008 重建两项队列索引后，38 张表内容、96 项索引定义与 4 个序列值一致。验证通过后删除 5432 上的原项目库，保留 Homebrew 服务。

- 实测 `bash -n scripts/db.sh`、启停、状态、备份及失败路径、向量查询。删除旧库并重启后，现有 JAR 非 Web Mock 启动通过，观察到 15432 JDBC 连接，Flyway 18 项通过，数据摘要未变。仅自审，未运行 Web、全套 CI 或真实模型。未设置开机自启。下一步继续 AI-004 的判断与引用质量复核。

**AI-004 · 单次真实 GLM 业务验证 DONE · 2026-12-15**　原库备份已在隔离库还原预演。IDEA 启动后确认 security_log_analyzer 的 18 个迁移均成功，原有 2,159 条事件、21 条告警、50 份文档保留。WebCloud 兼容本地配置值外围成对引号，未修改凭据文件。backend 下 `./mvnw -o -B -ntp package` 101 项通过，隔离 web-cloud 通过。

经负责人授权，管理员从页面对 synthetic-nginx-flood 发起一次 GLM-4.7-Flash 分析。数据库核对 CHAT 共 1 条，SETTLED，输入 414、输出 193 Token，业务 SUCCEEDED，耗时 3.63 秒。无重试，无 Embedding。知识增强、自动云端及其他样本未验证。已恢复默认 Mock。下一步复核[模型判断及证据引用质量](learning/ai-004-cloud-analysis.md)，进一步真实调用需单独授权。

**AI-004 A/B/C · DRAFT DELIVERED · 2026-12-15**　dev 基线 `799c1a4`，对应 FR-AI-01～07/09、FR-KB-03、NFR-COST-01。实现管理员手动 GLM、获准片段的 BGE-M3 按需向量化与重排、可选自动策略。默认 Mock，手动与自动业务云端分析共用每个 UTC 日 10 次硬上限。详见[操作说明、接口与设计](learning/ai-004-cloud-analysis.md)。

- 变更涉及 analysis、evaluation/cloudflare、knowledge、鉴权、V018、frontend/src/features/analysis、测试脚本及文档。持久化请求用途、预留与回执，独立检查来源、权限和知识可见性，租约恢复不重复发送。观察入口为 cloud-status、分析详情和 analysis_cloud_call。
- 本地 `./mvnw -o -B -ntp -Pcoverage verify` 100 项通过，`python3 backend/scripts/check-core.py` 12 套通过（60.8 秒），含隔离替身 web-cloud、跨角色拒绝、撤回隐藏、同键重放、失败保留额度、共享上限和并发提交。最终调整业务提示词、网络调试及替身互斥保护后，重复运行 100 项及 web-cloud 通过。前端 `bun test` 13 项及 `bun run build` 通过，Vite 有大包提示。`python3 backend/scripts/check-browser.py` 桌面和移动回归通过。
- 仅自审，未启用真实出站或自动化，未改动原项目库，未运行远端 CI。未建全库云端索引。下一步独立评审和另行批准的一条合成告警实测，核对输出、回执与实际额度。

**KB-003 / DATA-001 · DONE · 2026-12-15 原库导入**　完成本地备份和隔离还原预演，IDEA 后端切回 `security_log_analyzer`，Flyway 从 V009 升至 V017。V013 修复两个来源的检测水位，未重放历史事件。按清单校验文件哈希和批次键后，以原库管理员为导入人，单事务补入 7 份文档、477 个分块及 3 组测试数据。原库后台任务完成 Mock 索引和全部 37 批检测，2,127 条事件入库，1,482 行格式不支持，新增 18 条告警与 `datasets/logs/manifest.json` 逐项一致。通过 `pg_restore` 和只读 SQL 对比，原有事件、告警、分析及知识版本内容不变。总计 50 份已发布文档、3,623 个已索引分块、2,159 条事件、21 条告警、3 份分析。已删除本次预览库和临时账号配置。前端首页 HTTP 200，未登录访问 `/api/v1/auth/me` 返回 401。未验证个人密码，未调用云模型。后续主线为 LOG-003B。

**KB-003 / DATA-001 · 本地导入验证通过 · 2026-12-15**　同步 dev 至 `799c1a4`。通过 IDEA 的 SecurityLogAnalyzerApplication 和 dev 启动本地预览，使用独立 PostgreSQL 19.0 / pgvector 1.0.0 库。执行 `check-knowledge-corpus.py --index --record-counts`，50 份文档全部发布，3,623 块。更新语料 manifest、README 与[学习记录](learning/knowledge-corpus.md)。`python3 datasets/knowledge/tools/validate_corpus.py` 通过。backend 下 `./mvnw -o -B -ntp -Dtest=PublicLogSamplesTest test` 通过 3 项，`check-public-samples.py` 核对 37 个成功批次、2,127 条事件、18 条固定规则告警，1,482 行非支持格式按预期拒绝。Chrome 实测证据分页与 T1110 检索。只用本地 Mock，无真实云调用，未运行全量回归或检索对比评估。后续主线仍为 LOG-003B。

**最新** · [ANO-001A](learning/ano-001a-z-score.md) 和 [ANO-001B](learning/ano-001b-statistical-detection.md) 已在本地完成离线评分和合成覆盖集成验证，待评审。下一项为 LOG-003B，接入持续采集及真实覆盖证明。

开发按个人项目节奏推进。已跑通本机合成 SSH JSON 导入、阈值告警和证据查询，并提供单页前端。已增加 SSH 认证文本导入。已增加日志列表、筛选与详情并交付本地基础认证。LOG-002 新增 Nginx Combined 导入和三条规则检测。KB-001 增加知识文档导入、版本与分块。环境继续限于本机合成数据。

| ID | 任务 | 状态 | 依据 / 下一步 |
|---|---|---|---|
| INIT-001 | 项目目标与技术栈 | DONE | Java 21、Spring Boot、React、PostgreSQL + pgvector |
| INIT-002 | 开发路线图 | DONE | 按业务切片推进，先本地，后部署 |
| INIT-003 | 软件需求规格说明书 | DRAFT DELIVERED | [SRS](REQUIREMENTS.md) 保留长期需求 |
| INIT-004 | 详细系统架构设计 | DONE | 负责人已评审，先实施最小闭环 |
| INIT-005 | 数据库字段及索引设计 | DONE | [当前设计](DATABASE.md) 已在原生 PostgreSQL 应用。原始全量草案归档 |
| INIT-006 | 本地开发环境 | DONE (USER CONFIRMED) | Windows 由负责人确认。macOS 原生数据库与 Java 21 的本次验收见下表 |
| INIT-007 | GitHub 仓库初始化 | DONE | 使用 SSH 和 `git ls-remote` 核验 GitHub `origin/main` 可访问 |
| INIT-008 | Spring Boot 初始化 | DONE | Maven Wrapper 构建和本机 HTTP 验收通过 |
| INIT-009 | React + TypeScript 初始化 | DONE | [前端](../frontend/) 包含 Bun 锁文件、告警表格、证据面板和演示导入 |
| INIT-010 | 项目专用 PostgreSQL + pgvector | DONE | 本机项目库 V001、V002 成功，pgvector 0.8.7 通过向量查询验收 |
| INIT-011 | 前后端及数据库连通测试 | DONE | 在隔离的原生 PostgreSQL 上通过前端、Spring Boot 和 Flyway 联调 |
| INIT-012 | 发布 v0.1.0 骨架版本 | DONE | 负责人已验收本机演示，发布提交 `7e5076e` 已合入 `main`，[GitHub Release](https://github.com/disi11usion/ai-security-log-analyzer/releases/tag/v0.1.0) 已发布 |

## 本机验收

| 检查 | 实际结果 |
|---|---|
| Java / Maven | 默认 Java 仍为 25。使用临时 Temurin Java 21.0.13.1，通过 Maven Wrapper 3.9.11 执行 `./mvnw package` 并运行 JAR |
| Spring Boot | 使用 4.1.3 稳定版，Spring AI 依赖随知识库和 AI 功能引入。[Spring Boot 4.1 系统要求](https://docs.spring.io/spring-boot/4.1/system-requirements.html) |
| PostgreSQL / Flyway | Homebrew PostgreSQL 19.0 的临时本机实例应用 V001，迁移历史记录 `001` 成功。pgvector 0.8.7 的本机余弦查询通过 |
| HTTP 回归 | 4 条事件无告警，第 5 条触发且可查看证据。重复事件、窗口与来源边界、无效 IP 导致整批回滚、非法输入以及同源并发批次均通过。回归脚本见 [check-demo.py](../backend/scripts/check-demo.py) |
| 环境边界 | 启动验证只使用临时数据库和本机端口，结束后关闭服务。当时登录、其他规则及真实云端调用待接入 |

## 本地开发库迁移

2026-12-07 使用 `wqf` 无密码连接 `127.0.0.1:5432/security_log_analyzer`。以 Spring Boot JAR 的非 Web 模式执行 Flyway，再用 `psql` 核验 V001 成功及三张业务表。初次应用 V001 时项目库尚未启用 pgvector。Flyway 提示 PostgreSQL 19 高于该版本已验证的 PostgreSQL 18，本次迁移实际成功。

## 后端复测

2026-12-07 初查 PostgreSQL 可用且 V001 成功，8080 无后端进程。使用 Java 21 启动连接开发库的后端后，`GET /api/v1/demo/alerts` 返回 HTTP 200 和空列表。使用 `python3 backend/scripts/check-demo.py --port 58047` 在隔离 PostgreSQL 测试库重跑阈值、证据、去重、输入校验、回滚和并发测试，全部通过。开发库只做了查询。

随后停止命令行后端，通过 IntelliJ IDEA MCP 启动现有 `SecurityLogAnalyzerApplication` 运行配置。启动时临时传入本机项目库连接参数，`GET /api/v1/demo/alerts` 返回 HTTP 200。

IDEA 直接启动时若未注入 `DATABASE_USERNAME`，后端现在默认使用 JVM 的系统用户名。使用 IDEA MCP 在无临时环境变量覆盖的情况下重新启动，PostgreSQL 连接和 8080 端口均正常。

## INIT-009 前端验收

- 新增 `frontend/` 应用、依赖锁文件和 Vite 本机代理，同步 README 与 SRS。HeroUI 负责界面，TanStack Table 管理排序，TanStack Query 管理查询和导入后的缓存刷新。
- 执行 `bun install --frozen-lockfile` 和 `bun run build`，锁文件校验、TypeScript 检查和构建通过。Vite 提示主 JS 包约 620 kB，gzip 后约 190 kB。
- 临时 Chrome 自动化连接 Vite、Spring Boot 和隔离 PostgreSQL，验证空态、5 条导入、1 条告警及 5 条证据、重复导入、390px 窄屏证据入口、Escape 关闭证据面板及 HTTP 502 后刷新恢复。开发库没有写入测试数据。
- 需求追踪为 FR-LOG-02 的合成数据入口、FR-DET-03/04 的证据展示及重放去重、FR-ALT-01 的告警查看。正式上传、权限和组合筛选留在后续切片。

## INIT-010 向量扩展验收

- 新增 `V002__enable_pgvector.sql`，通过 Java 21 与 Maven Wrapper 执行 `./mvnw -o -B -ntp package` 构建成功。使用 Spring Boot 非 Web 模式连接本机 `security_log_analyzer` 并应用 V002。
- `psql` 核实 pgvector 0.8.7 和 Flyway 的 001、002 成功记录。只读查询验证两条二维合成向量按余弦距离 0、1 排序，断言通过。查询未写入业务表。
- Flyway 对 PostgreSQL 19 仍提示版本高于已验证范围。本次迁移成功。向量表、索引及 Embedding 调用留到知识库切片。下一项是 INIT-012 本地演示验收和 v0.1.0 整理。

## INIT-012 本地演示验收

- 在本地 `dev` 使用 Java 21 运行 Maven Wrapper 打包，执行 `bun install --frozen-lockfile`、`bun run build`，均通过。
- 使用打包 JAR 和 Vite `preview` 在空的隔离数据库中验收。Flyway 从零应用 V001、V002，pgvector 0.8.7 可用。Chrome 验证导入、去重、证据、窄屏及错误恢复。数据库断言确认 5 条事件、1 条告警。
- 新增 [v0.1.0 演示说明](releases/v0.1.0.md) 并从 README 链接。`git ls-remote` 确认标签 `v0.1.0` 指向发布提交 `7e5076e`。通过 Chrome 发布并验证 [GitHub Release](https://github.com/disi11usion/ai-security-log-analyzer/releases/tag/v0.1.0)。
- 从 `dev` 创建本地 `release/v0.1.0`，沿用 IDEA 后端及 Vite 前端，在 Chrome 复验本机已有样本。重复导入显示新增 0 条、重复 5 条，原告警仍有 5 条证据。

## 本机数据库密码认证

2026-12-08 为 `wqf` 设置数据库密码，项目库 `security_log_analyzer` 的本机 IPv4、IPv6 和 Unix Socket 连接均要求 SCRAM 认证。已验证无密码连接被拒绝，以及正确密码下 `psql` 登录、Spring Boot 非 Web 启动和 Flyway 两条迁移校验通过。本机密码已迁移到 Git 忽略的 `backend/.env`，文件权限为 `0600`。Spring Boot 将其作为 Properties 格式读取。Java 21 下重新打包后，移除数据库环境变量，分别从项目根目录和 `backend/` 运行 JAR，两次启动和 Flyway 校验均通过。使用 IDEA 原有运行配置启动，告警接口返回 HTTP 200。 随后将 `SERVER_ADDRESS`、`DATABASE_URL` 和 `DATABASE_USERNAME` 也集中到 `backend/.env`，提供无密码的 `backend/.env.example`。重新打包后，在无对应环境变量时验证项目根目录启动只监听 `127.0.0.1`、告警接口 HTTP 200，`backend/` 非 Web 启动与 Flyway 校验通过。

## SSH 认证文本导入

2026-12-08 在 `dev` 完成首个日志解析切片，对应 FR-LOG-02～05、FR-DET-02/03。新增逐行解析及 UTF-8、行数和大小限制，复用现有数据库事务和 5 分钟告警窗口。前端显示入库数、拒绝数和原始行号。学习路径和练习见 [SSH 文本导入学习笔记](learning/ssh-text-ingestion.md)。

- Java 21 下 Maven Wrapper 打包、`bun run build` 和 `git diff --check` 通过。
- 在独立空测试库执行 `python3 backend/scripts/check-ssh-text.py --port 58047`，验证混合批次、成功事件排除、IPv4/IPv6、时区与夏令时异常、UTF-8 和请求上限。
- Chrome 在另一空测试库复验原有 JSON 导入和重放，并通过文本表单验证 7 条中入库 6 条、拒绝 1 条，告警详情显示 5 条证据。另用 `check-demo.py --port 58047` 复跑 JSON 阈值、去重、输入回滚和并发测试，全部通过。测试未写入日常开发库。
- 当前支持贴入本地合成 SSH 认证文本。无事件 ID 的文本重放会重新计数。登录、正式上传、其他 Linux 服务和 Nginx 解析仍待开发。

## SSH Demo 数据访问重构

2026-12-08 在 `dev` 完成重构，待负责人审查。新增三个 JdbcClient Repository、共享 `SqlLoader`、七个 SQL 文件及加载测试。服务层继续管理事务和固定窗口规则，HTTP 契约和 Flyway 迁移保持原样。沿用 FR-LOG-05、FR-DET-02/03/04 的行为要求。[学习笔记](learning/ssh-jdbc-repositories.md)

- Java 21 下执行 `./mvnw package`，4 项 SQL 加载测试通过。核对 JAR 内的 7 个 SQL 条目和源文件一致，并与重构前语句逐条比对。
- 从仓库外执行 `java -jar`，用不同的空 PostgreSQL 库分别运行 `python3 backend/scripts/check-demo.py --port 58047` 和 `python3 backend/scripts/check-ssh-text.py --port 58047`，均通过。新增断言覆盖告警详情响应字段、证据排序、未知告警返回 404 和文本证据的空外部 ID。
- 在独立库用数据库锁控制并发时序，实测告警详情事务在另一事务提交新事件后仍返回原快照的 5 条证据。下一次请求返回 6 条。
- 等待审查后，再继续日志列表与查询。

## LOG-001 日志列表与查询

2026-12-08 在 `dev` 完成并通过本地验收，负责人已审查。实现 FR-LOG-06 的本地演示子集。

- 新增 `log` 包的 JdbcClient Repository、HTTP 接口和独立 SQL 片段。实现来源、IP、事件类型及时间范围组合筛选。按事件时间和 UUID 倒序，采用从 0 开始的 OFFSET 分页，每页默认 50 条、最多 200 条。
- 前端添加 `/logs` 路由，以已选定的 TanStack Router 做导航。HeroUI 与 TanStack Table 呈现当前页，TanStack Query 管理列表、来源和详情查询。验证了按需加载、空提示、错误提示和重试。
- 本机 PostgreSQL 隔离库中，使用 60,000 条事件、32 个来源实测 `EXPLAIN (ANALYZE, BUFFERS)`，据此新增 V003 的时间和 UUID 索引。默认首页从扫描 60,000 条并排序改为索引读取 51 条。组合查询仍使用原检测索引。详见 [实测数据库计划](DATABASE.md#日志查询索引)。
- Java 21 下 Maven Wrapper 打包及 4 项 SQL 加载测试、`bun install --frozen-lockfile`、`bun run build` 通过。用打包 JAR 在三个隔离测试库运行 `check-log-explorer.py`、`check-demo.py` 和 `check-ssh-text.py`，全部通过。Chrome 通过构建预览复验筛选、分页、详情、空态、加载、错误恢复和 390px 宽度。
- V003 在隔离测试库验证。日常开发库中的迁移在下次用新版后端启动时执行。可见字段限于现有标准化事件，全文和级别筛选及认证留在后续切片。构建仍提示主 JS 包约 705 kB。[LOG-001 学习笔记](learning/log-explorer.md)

## 前后端源码目录整理

2026-12-08 在 `dev` 整理源码目录并更新架构与学习文档链接。后端保留功能分包，并将 API、用例、解析、模型和 Repository 按职责放入子目录。前端以入口、告警、导入、日志查询及共享基础实现归类。该整理保留现有路由、SQL 资源、迁移和依赖版本。

从新构建目录执行 Java 21 Maven Wrapper 打包，4 项测试通过。`bun run build` 通过。使用新打包 JAR 在隔离库执行 `check-demo.py`、`check-ssh-text.py`、`check-log-explorer.py`，并通过 Chrome 复验日志查询。负责人已审查本次整理。[源码目录学习笔记](learning/source-layout.md)

## AUTH-001 基础用户认证 · DONE

2026-12-08 在 `dev` 完成本地认证切片。Spring Boot 4.1.3 解析到 Spring Security 7.1.3 和 Spring Session JDBC 4.1.2。V004 追加用户、角色和 PostgreSQL 会话结构，由 JdbcClient 与独立 SQL 读写账号。本地配置首次创建管理员，BCrypt 成本为 12。

- 登录验证 CSRF 并轮换会话 ID，注销销毁当前会话。账号禁用、密码哈希变化和角色关系修改更新权限版本，旧会话在下一次请求时失效。ADMIN、ANALYST 都能访问现有演示业务，管理员身份检查接口只允许 ADMIN。
- 前端新增登录、路由保护、身份展示、退出和会话失效处理。浏览器通过同源 Vite 代理访问 API，认证凭据由 HttpOnly Cookie 承载。
- Java 21 执行 Maven Wrapper `package`，4 项现有 SQL 测试通过。前端 `bun run build` 通过，主 JS 包仍有体积提示。四个独立 PostgreSQL 测试库运行打包 JAR，`check-auth.py` 验证密码、401、403、CSRF、跨源预检、Cookie、JDBC 会话、轮换、空闲过期、注销重放、角色变化和禁用。JSON 导入、SSH 文本导入及日志查询回归均通过。
- Chrome 通过 Vite 构建预览验证 390 px 宽度下的路由保护、密码错误、登录后导入、刷新保持登录、退出和账号禁用后的重定向。V004 在隔离库应用，实际开发库将在下次启动新版后端时迁移。
- FR-AUTH-01 的本地登录闭环已验证，FR-AUTH-02 的基础 RBAC 与账号禁用已验证。完整用户管理和授权变更 API、机器凭据（FR-AUTH-03）、持久化审计（FR-AUTH-04）、登录限流与 HTTPS 部署验收后续交付，AT-01 仍为部分覆盖。[学习笔记](learning/spring-security.md)

## LOG-002 Nginx 日志解析与多规则检测 · DONE

2026-12-08 在 `dev` 交付。新增 Combined 解析器、统一 `SecurityEvent` 模型、V005、三条内置规则及证据分页。保留 JdbcClient 与独立 SQL、来源行锁、批次事务、事件去重、告警幂等和 REPEATABLE_READ。旧迁移及 6–36 字节管理员初始化密码约束保持原样。

- 工作台支持 Nginx 样本、入库统计、拒绝原因和脱敏预览，并显示规则名称、严重度、命中数和分页证据。Log Explorer 增加 HTTP 方法、状态码、脱敏路径的展示和组合筛选。
- Java 21 Maven Wrapper `package` 的 4 项 SQL 资源测试及 `bun run build` 通过。Vite 仍提示主 JS 包体积。打包 JAR 在独立库通过 `check-nginx.py`、`check-demo.py`、`check-ssh-text.py`、`check-log-explorer.py` 和 `check-auth.py`。覆盖阈值前后、窗口边界、跨批次、来源和 IP、并发、显式 ID 去重、非法输入、HTTP 证据分页与脱敏。
- 含已有管理员、SSH 日志和告警的独立 V004 库升级至 V005 后，原账号和证据均可访问。Chrome 在 390 px 构建预览通过 Nginx 导入、错误及解析预览、规则严重度、120 条证据翻页、HTTP 筛选与详情。
- 对 60,000 条合成 HTTP 记录运行 `EXPLAIN (ANALYZE, BUFFERS)`。频率计数、4xx 证据和 HTTP 查询首页继续使用既有索引，V005 未增加索引。[执行计划](DATABASE.md#http-事件与规则查询)
- 追踪 FR-LOG-02～06、FR-DET-02～04 和 FR-ALT-01 的本地交付范围。内置规则仅覆盖 FR-DET-01 的固定定义，规则配置与版本仍待做。Combined 文本无事件 ID，重放重新计数。迟到截止线、正式告警调查和完整 AT-02/03 验收仍待后续切片。[Nginx 学习笔记](learning/nginx-log-ingestion.md) · [检测学习笔记](learning/detection-engine.md)

## KB-001 安全知识库与文档分块 · DONE

2026-12-08 在 `dev` 实现 `knowledge` 模块、V006 和 `/knowledge` 页面。V006 新增文档、不可覆盖版本和有稳定 UUID 的分块三表。应用以 JdbcClient 和独立 SQL 执行。文档行锁保护并发版本号及生命周期，规范化内容的 SHA-256 识别重复版本。上传使用同步 201，文档状态为 CHUNKED。保留 6–36 字节初始化密码限制和会话、RBAC、CSRF 防护。

- ADMIN 可导入、上传版本、预览、撤回及逻辑删除。ANALYST 仅读取共享且未撤回或删除的文档与历史。预览以纯文本显示。上传限制为 256 KiB、100,000 码点、512 块，默认块长 800、重叠 100 码点。
- Java 21 Maven Wrapper `package`（12 项测试）和 `bun run build` 通过，Vite 仍有主 JS 包体积提示。独立 PostgreSQL 空库完整迁移成功，含已有管理员、SSH 事件和证据的 V005 库升级成功。
- 隔离库执行 `check-knowledge.py`，覆盖文件限制、并发版本、重复内容、块唯一性、事务回滚、越权与 CSRF、生命周期和八篇原创文档。Chrome 390 px 构建预览验证了登录保护、上传、历史与翻页、HTML 纯文本呈现、撤回和逻辑删除。SSH JSON、SSH 文本、Nginx、日志查询及认证 HTTP 回归通过。
- FR-KB-01 覆盖本地文档导入与版本记录，FR-KB-05 提供八篇有来源和许可的演示知识。FR-KB-02 只覆盖分块和原文定位，FR-KB-04 只覆盖撤回、逻辑删除和历史保留。FR-KB-03、Embedding、索引发布与 AT-05 验收仍待后续切片。日常开发库将在新版后端启动时应用 V006。

[知识库学习笔记](learning/knowledge-base.md) · [分块学习笔记](learning/text-chunking.md) · [ADR-005](adr/ADR-005-Knowledge-Version-And-Chunk-Identity.md)

## KB-001A v2.0 英文证据语料 · DRAFT DELIVERED

2026-12-08 在 `dev` 交付待审版本。8 篇项目手册按源码与引用重新撰写，收录 16 篇有授权的独立英文论文和 5 份固定提交的 OWASP 指南。21 条外部参考保留书目与链接，其中包含已核实开放许可但未完成结构化转换的论文。论文原文来源、许可、质量评分及排除原因均有记录。[语料说明](../datasets/knowledge/README.md) · [质量审查](../datasets/knowledge/QUALITY_REVIEW.md)

- 共 41 个可导入 Markdown 文件、1,607,931 UTF-8 字节、1,595,580 个 Unicode 码点、3,138 个实际 Java 分块。已在独立 PostgreSQL 通过全部 HTTP 导入、SHA-256、归属与元数据、标题路径、逐块定位和重放检查。12 项 Maven 测试通过。[HTTP 验证脚本](../backend/scripts/check-knowledge-corpus.py)
- 离线验证覆盖许可、哈希、正文重复、59 条引用映射与评估引用。检索用例为 30 组独立业务问题，每组中英文各 1 条，单独存放。嵌入、检索和生成评估尚未执行。[检索评估集](../datasets/evaluation/knowledge-retrieval/README.md)
- FR-KB-05 增加了可追溯的英文演示语料。复杂公式和图表以出版社原文为准。负责人待复核引用强度、可能遗漏的更正和评估标注。KB-002 可使用清单按语料层选择材料，保留共同 source ID 和 DOI，测试来源级去重与跨语言检索。[知识语料学习笔记](learning/knowledge-corpus.md)

## REV-001 自动化安全分析架构修订 · DRAFT DELIVERED

2026-12-09 在 `dev` 以 `4b2dfda05957976efc0bdcca1f8b17361d9350da` 为实现基线。由分析员按需发起的设计，演进为固定规则及 Java Z-Score 驱动、支持自动与人工入口的证据化分析流程。知识库定位为分析基础设施。当前实现与目标设计分别标记。本切片交付范围为定位、SRS、架构、数据库规划、路线与下一切片指令。[ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)

- UC-05、FR-AI-01/09 增补自动策略、幂等、聚合、冷却、预算、权限、限流、失败恢复及版本追溯。FR-ANO-01～04、FR-LOG-08、DR-08/09、AT-11～13 追踪统计检测、持续采集、自动化及端到端验收。
- 自动流程先复用固定规则和分页证据，后续接收统计信号。V002、V006 的扩展、版本及分块为 KB-002 数据基础。供应商、模型、价格、预算和数据许可待确认，真实云端自动分析默认关闭。
- 验证依据为 Git 基线和实际源代码，执行 `git diff --check`、Markdown 本地链接及锚点检查、需求/验收与任务路线编号对照，并验证改动仅包含 Markdown。运行 `python3 datasets/knowledge/tools/validate_corpus.py` 通过。新增业务测试、模型调用和端到端验收为 NOT RUN。

### KB-002 · Embedding 与语义检索

本地 Mock 切片 DONE。Spring Boot 4.1.3、Spring AI 2.0.3 和 Java 21 通过构建验证。V007 新增模型空间、带租约的构建任务、分块向量、活动空间和文档发布指针。通过 JDBC 短事务提交批次及发布。ADMIN 可构建最新版本、查询任务及切换空间，ADMIN 和 ANALYST 可按语料类别搜索。后端 `KnowledgeRetrieval` 直接供 AI-001 调用。读取时验证可见性、活动空间和发布状态，返回 Source、Document、Version、Chunk ID 和原文码点区间。

- **需求覆盖。** FR-KB-02 完成本地 Embedding、持久化和显式发布，FR-KB-03 完成内部服务和人工检索，FR-KB-04 完成撤回、删除遮蔽和独立空间切换。FR-KB-05 沿用 KB-001A，按规范化内容哈希匹配清单来源和类别。AT-05 的本地流程已验证，真实模型检索质量目标、出站授权、用量和预算原子扣减待实施。
- **运行限制。** 词项 Mock 256 维，精确余弦排序默认 K=5、最大 10。批大小 24，最长 3 次自动尝试，60 秒租约，调用时限 5 秒，单进程并发最多 4。日常开发库尚未执行本次迁移或批量建索引。后端下次启动会应用 V007。
- **复现方式。** 运行 `cd backend && ./mvnw package`、`cd frontend && bun run build`、`python3 datasets/knowledge/tools/validate_corpus.py`。用打包后端分别连接空的 `auth_test_vector_*` 和 `auth_test_knowledge_corpus_*` 隔离库，配置 `AUTH_TEST_USERNAME`、`AUTH_TEST_PASSWORD` 与相应 PostgreSQL 客户端连接。运行 `python3 backend/scripts/check-vector-retrieval.py --port <port> --database <vector-db>`；在另一库运行 `python3 backend/scripts/check-knowledge-corpus.py --port <port> --database <corpus-db> --index` 后执行 `python3 backend/scripts/evaluate-vector-retrieval.py --port <port>`。
- **回归结果。** Maven Wrapper 14 项测试通过并打包，Bun 构建和语料验证通过。用打包后的 JAR 验证空库迁移、含旧告警的 V006 升级、并发重复提交、第二批失败后续跑、撤回与发布并发、空间切换、隔离与停用。知识管理、认证、SSH、Nginx 及日志查询集成回归通过。 Chrome 390 px 验证建索引、分类搜索、纯文本显示、版本切换、撤回和逻辑删除。Flyway 提示本次 PostgreSQL 19 高于其已验证的 18，Vite 提示单个构建产物超过 500 kB。
- **AI-001 交接。** 从告警证据构建有界查询，使用内部自动主体及告警分析用途调用检索，将版本化引用纳入 Mock 分析证据快照。[检索学习笔记](learning/semantic-retrieval.md)

在隔离 PostgreSQL + pgvector 中导入 41 个语料文件，发布 41 个索引及 3,138 个分块。使用 30 组中英文配对问题，组合、论文、指南与手册四种范围共执行 240 次检索。按来源去重后评分。无正例的问题不计入对应语料层的 Hit、Recall 和 MRR。延迟包含本机 HTTP 与 CSRF 获取。

| 语料层 | 语言 | 有正例 / 查询 | Hit@5 | Recall@5 | MRR@5 | p95 毫秒 | 重复来源比例 |
|---|---|---:|---:|---:|---:|---:|---:|
| 组合 | EN | 30/30 | 0.233 | 0.117 | 0.169 | 26.7 | 0.140 |
| 组合 | ZH | 30/30 | 0.067 | 0.050 | 0.042 | 25.2 | 0.247 |
| 论文 | EN | 5/30 | 0.200 | 0.200 | 0.200 | 24.0 | 0.193 |
| 论文 | ZH | 5/30 | 0.200 | 0.200 | 0.067 | 23.1 | 0.273 |
| 指南 | EN | 6/30 | 0.333 | 0.333 | 0.208 | 6.6 | 0.387 |
| 指南 | ZH | 6/30 | 0.500 | 0.500 | 0.194 | 5.7 | 0.407 |
| 手册 | EN | 29/30 | 0.690 | 0.638 | 0.490 | 3.7 | 0.180 |
| 手册 | ZH | 29/30 | 0.724 | 0.655 | 0.339 | 3.5 | 0.180 |

Mock 结果未达到组合语料 Hit@5 ≥80% 的验收目标。真实模型质量和生产负载验证均为 NOT RUN。

### AI-001 · Evidence Builder and Mock RAG Analysis

2026-12-09 从 `dev` 的 `d5d266e` 建立 `codex/ai-001-mock-rag`。V008 新增 `alert_analysis`，异步保存手工分析任务、脱敏证据快照、结果和引用。告警抽屉可发起分析、重跑和切换历史。默认本地 Mock，`analysis.mock.enabled=false` 时任务以 `MODEL_DISABLED` 跳过。

- **范围。** FR-AI-01 已覆盖人工发起、请求重放和分析历史。FR-AI-03/04 实现本地结构校验、别名映射和撤回遮蔽。FR-AI-05/07 实现当前 Mock 的字段白名单、上下文大小限制和无处置能力。AT-06/07 的真实模型出站、预算与真实质量验收仍待 AI-002。FR-AI-09 和 AT-12 的自动策略、跨告警聚合、调度限额及预算留给 AI-003。
- **设计。** 每次固定告警规则、UTC 窗口、命中数和最多 20 条证据。按规则和状态类别生成检索查询，内部主体只取共享知识，最多取 5 个块并按来源去重。找不到知识时保留证据分析及限制说明。租约保证过期任务可恢复，并拒绝旧工作器的迟到写入。
- **复现。** 运行 `cd backend && ./mvnw package` 和 `cd frontend && bun run build`。打包后端连接空的测试数据库，准备测试管理员账号和 PostgreSQL 客户端连接，运行 `python3 backend/scripts/check-mock-analysis.py --port <port> --database <auth_test_ai001_...>`。另启用 `analysis.mock.enabled=false` 的后端，使用独立库和脚本的 `--disabled` 验证停用状态。
- **验证。** Java 21 下 Maven Wrapper 17 项测试通过并打包，Bun 构建通过。打包 JAR 在隔离 PostgreSQL 测试库验证空库迁移、V007 升级、请求并发重放、证据上限、重跑历史、RAG 引用溯源、共享权限、CSRF、撤回、租约恢复、账号失效与模型停用。认证、SSH、Nginx、日志查询、知识管理和向量索引回归通过。Chrome 390 px 验证告警抽屉中的异步分析、无知识回退、重新分析和历史切换。Flyway 仍提示 PostgreSQL 19 高于其已验证版本，Vite 仍报告单一构建产物超过 500 kB。日常开发库尚未应用 V008。
- **交接。** AI-002 可在 `AnalysisModel` 和结果验证器的边界接入 Spring AI Chat，按 ADR-004 实现受控出站、Token 预算和用量账本。[学习笔记](learning/mock-rag-analysis.md)

### QA-001 · Retrieval Accuracy、Evidence Grounding 与 RAG 质量

在同时包含 KB-002 与 AI-001 的 ede5a45 基线上开发。V009 增加 PostgreSQL GIN 全文索引，混合检索、规则化中英文词典、RRF 和来源多样性已接入。默认实验配置由开发集选择。保留原语料、向量和接口路径，新增两份原创调查手册及八份仅参考的官方资料。

新证据快照在一次窗口读取内计算完整统计及最多 20 条代表样本。添加版本化知识正文上下文、引用区间校验和可计算结论校验。历史 v1 JSONB 仍可读，开启新版时同时支持 v2。新增分析只取当前发布且可访问的共享知识，历史撤回引用按旧数据保留政策遮蔽。

- **本地检索。** 组合历史集 EN/ZH 由 23.3%/6.7% 提升至 76.7%/46.7%。追加语料后为 73.3%/46.7%。独立集分别为 EN 70%、ZH 60%、混合 60%，无答案 2/6。完整消融、章节率、延迟及机器记录见[评估结果](evaluation/qa-001-results.md)。
- **工程验收。** Java 21 下 Maven Wrapper 22 项测试与打包、Bun 构建、语料静态检查通过。隔离库通过全新迁移、V008 升级、语料导入、九个既有脚本回归及 20 个 HTTP 合成验证。Chrome 390 px 验证告警分析历史、知识检索模式、分类、候选数、低相关提示及不可信正文纯文本渲染。真实模型推理、出站和语义评审暂未运行。
- **下一阶段。** AI-002 按 ADR-004 验证真实供应商计费、出站与上下文遮蔽方案，独立标注忠实度和引用支持。[实施计划](plans/AI-002-Real-LLM-Integration.md) · [ADR-007](adr/ADR-007-Hybrid-Retrieval-and-Evidence-Grounding.md)

### Java 25 构建基线

2026-12-10 将 Maven 编译目标、开发要求和架构说明统一为 Java 25。本机 IDEA 的 Project SDK 与终端 `JAVA_HOME` 原已选择 JDK 25。Maven Wrapper 3.9.11 在 JDK 25.0.2 的空构建目录完成打包，22 项测试通过。编译日志为 `release 25`，`javap -verbose` 确认产物字节码版本 69。打包 JAR 使用 JDK 25 在独立空 PostgreSQL 库启动，Flyway 迁移与认证、SSH 演示、向量检索和 Mock RAG 四项 HTTP 回归通过。Maven 启动仍提示内置 Guice 使用已弃用的 Unsafe 方法。旧发布标签与历史实验保留原版本记录。

[ADR-008](adr/ADR-008-Java-25-Baseline.md) · [JDK 与 Maven 学习笔记](learning/java-build-version.md)

### Maven 后端依赖升级

2026-12-10 升级 Spring Boot 4.1.3 → 4.2.0 与 Spring AI 2.0.3 → 2.1.0。父 POM 将 Spring Framework 提升至 7.1.0、Spring Security 至 7.2.0、Spring Session JDBC 至 4.2.0、HikariCP 至 7.1.0、JUnit 至 6.1.3，并同步更新 Maven Compiler 3.16.0 和 Surefire 3.6.1。显式覆盖 Flyway 13.13.0、Hibernate Validator 9.2.0.Final、PostgreSQL JDBC 42.7.15 与 Tomcat 11.0.30。保留 Maven Wrapper、Java 25 和本地 Mock。

JDK 25.0.2 运行 Maven Wrapper `clean package`，22 项测试通过。隔离 PostgreSQL 测试覆盖空库、由 Flyway 12.4.0 建立的 V008 旧库升至 V009，以及认证、SSH、Nginx、日志查询、知识库、向量检索和 Mock RAG 回归。JAR 内核对了实际打包的版本。日常开发库未用于此次测试。

[ADR-009](adr/ADR-009-Spring-Platform-Dependency-Upgrade.md) · [Maven 依赖管理学习笔记](learning/maven-dependency-management.md)

## REV-002 工程目标与持续质量治理 · DRAFT DELIVERED

2026-12-10 基于 `dev` 的 `8ac939e` 与 `main` 的 `e4eb231` 统一工程路线。保留安全日志平台的业务定位、REV-001 及 KB-002、AI-001、QA-001 的交付。仓库内检测、检索和分析现状与未来架构分列。下一项为 ENG-001，先以既有 Maven 测试、前端构建和一条隔离库烟测建立轻量验证入口。负责人要求初期以开发进度为主，覆盖率测量移到 ENG-002 报告阶段。

- 更新 README、AGENTS、SRS、架构、进度和 AI-002 实施计划。新增 [ADR-010](adr/ADR-010-AI-Native-Software-Engineering-and-Continuous-Quality-Governance.md)、[质量策略](engineering/QUALITY_STRATEGY.md)、[AI 开发流程](engineering/AI_DEVELOPMENT_WORKFLOW.md)、[ENG-001 实施指令](plans/ENG-001-Software-Engineering-and-Automated-Testing.md)和[学习笔记](learning/engineering-quality-governance.md)。
- 原 REV-002 草案交付时运行既有 Maven Wrapper `test`，22 项通过。运行 `bun run build`，类型检查与构建通过，Vite 仍提示主包体积；语料校验通过，43 个文件、3,146 个已测分块。验证 37 个新增本地链接及锚点、14 个路线任务编号、ADR-010 唯一性和纯文档 diff。该轮未运行数据库迁移、浏览器验收、覆盖率、扫描或性能实验，旧结果保留其版本和条件。
- GitHub Actions 只有占位文件。覆盖率、正式门禁、可观测性和 Docker/Cloudflare 环境均待实施。数据库规划未改变，V001–V009 保持当前物理基线。待负责人评审初始工具、覆盖率、阻断条件和运行试点范围。

2026-12-10 两阶段修订基于 `dev` 的 `428cd0f`。核对任务日期、依赖、文档链接与 Markdown diff。本轮只修订文档，未重新运行应用、构建或数据库测试。

## ONBOARD-CLAUDE-001 首次审查与 LOG-003 契约 · DRAFT DELIVERED

2026-12-11 基于 `dev` 的 `b795c1a` 完成只读审查。JDK 25.0.2 运行 Maven Wrapper `test`，22 项通过；`bun install --frozen-lockfile` 与 `bun run build` 通过。PostgreSQL 集成脚本、迁移与浏览器验收本次为 NOT RUN。审查报告见 [Claude Onboarding Report](https://claude.ai/artifact/7DCQ4jKAEUqdWNNJfVaP57)。

- 负责人批准 ENG-001 规格，并把分析任务租约测试列入验收（审查发现 F1：分析任务不续约，完成写入为 0 行时没有记录）。
- 负责人确认在 LOG-003 实现 ADR-003 的检测队列（F3），并要求同时定义无 ID 日志的接收幂等（F2）。新增 [LOG-003 实施计划](plans/LOG-003-Detection-Queue-and-Ingestion-Idempotency.md)，并为 ADR-003 补充实施状态。REV-002、架构和数据库规划同步加上链接。
- 负责人批准：LOG-003 拆为 LOG-003A（服务端检测队列、水位与迟到、批次幂等）和 LOG-003B（采集、凭据、检查点），LOG-003A 在 AI-003 之前完成；导入 API 改为返回批次与检测状态；迟到与未来时间容差均为 5 分钟。具体日期未调整，按任务顺序执行。
- 本次只修改 Markdown，未改代码与迁移。

## UI-001 前端视觉与交互重做 · DRAFT DELIVERED

2026-12-11 基于 `dev` 的 `5b980c9`，在分支 `claude/project-thread-db8m5a` 重做前端视觉与交互，不改 API 契约、后端和数据库，不新增依赖。设计说明见 [学习笔记](learning/frontend-ui-redesign.md)。

- 新增左侧导航外壳、共享页面组件和统一设计令牌；告警页改为概况 + 带严重度色条和阈值刻度的告警表，知识库文档详情改为右侧抽屉，导入移入抽屉（示例 / SSH / Nginx 标签页）；调查抽屉按“摘要 → 证据 → Mock 分析”排列。日志、知识库和登录页同步重做。README 中的操作步骤同步更新。
- 运行 `bun run build`，类型检查与构建通过，仍有主包体积提示。使用不进仓库的合成 mock 服务在桌面和移动尺寸截图检查主要页面。真实后端联调、浏览器自动化测试为 NOT RUN。
- 未围绕同步 `alertsUpdated` 新建 UI，待 LOG-003A 契约落地后替换为批次与检测状态。待负责人评审视觉方向。

## ENG-001 模块审查与核心测试 · DRAFT DELIVERED

- 2026-12-12，基于 `dev@e54df6d`。更新 README、本进度、[学习笔记与复验命令](learning/eng-001-core-checks.md) 和 `backend/scripts/check-mock-analysis.py`。仅自审，待独立评审和负责人确认。
- `(cd backend && ./mvnw package)` 通过 22 个测试，`(cd frontend && bun run build)` 通过，主包仍超过 500 kB。两个隔离空库各成功应用 9 条迁移，`check-demo.py` 与 `check-mock-analysis.py` 通过。新增租约拒写、有效写入、重领快照与耗尽终态断言。
- F1 的未续约和零行更新缺少诊断仍待处理。未改生产行为，未跑浏览器联调、CI、覆盖率和全量回归。下一项 ENG-002 复用上述命令建立 CI 报告。

## ENG-002 CI 与覆盖率基线 · DRAFT DELIVERED

- 2026-12-12，`dev@e54df6d` 加本地 ENG-001。新增 [工作流](../.github/workflows/ci.yml)、`backend/scripts/` 下的 check-core.py、quality-report.py、scan-dependencies.sh。更新 backend/pom.xml、README、质量策略、本进度与[学习笔记和复验命令](learning/eng-002-ci-baseline.md)。
- 本地 `./mvnw -B -ntp -Pcoverage verify` 22 测试通过，JUnit 行 26.62%、分支 31.11%。Bun 冻结安装及构建通过，保留体积警告。两轮隔离库迁移与核心测试通过。jdeps 13 条跨模块依赖。Trivy 识别 JAR 80 包及 Bun 144 包，本次 0 条发现。actionlint 通过。
- 2026-12-12 按负责人要求将 CI 与本地主版本统一为 PostgreSQL 19。更新 ci.yml、check-core.py 及 ENG-002 学习笔记。actionlint 通过，`python3 backend/scripts/check-core.py` 两套测试均报告 PostgreSQL 19.0、pgvector 1.0.0、9 条迁移成功。模拟 16.10 被拒绝，19.1 被接受。
- 2026-12-12 更新 frontend/package.json 和 ENG-002 学习笔记，显式用 Bun 执行 tsc 和 Vite。临时 node 替身让旧命令以 91 退出，新命令在同一环境下通过 `bun install --frozen-lockfile --offline` 和 `bun run build`，普通环境复跑构建通过，主包体积警告仍在。CI 沿用 Bun 1.4.5。
- 2026-12-12 更新 ci.yml、frontend/package.json、check-core.py、README 与学习笔记，新增 check-toolchain.py。CI 固定 Python 3.15.3，兼容下限 3.15.2。工具链检查通过 Java 25.0.2、Maven 3.9.11、Bun 1.4.5。actionlint、Maven 离线 verify（22 测试）、Bun 离线冻结安装与构建、两套 PostgreSQL 19.0 / pgvector 1.0.0 集成测试及版本边界检查通过。
- 后续已推送 `3a9941c` 至 dev。[Core CI](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/48937500288) 两个作业成功，22 个单测及两套隔离库测试通过，core-evidence 已下载验证。未启用覆盖率阻断，待独立评审。

## AI-002A 本地 Embedding 适配与发布验证 · DRAFT DELIVERED

- 2026-12-12，基于 dev 的 `3a9941c`。新增 BgeM3EmbeddingModel、对应 JUnit 和 bge_fixture.py，调整 LocalEmbeddingPort、check-core.py、check-vector-retrieval.py。更新 README、AI-002 计划、ADR-001、本进度和[学习笔记](learning/ai-002a-bge-m3.md)。
- `(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 25 项通过。`python3 backend/scripts/quality-report.py` 行 28.53%、分支 34.10%。`python3 backend/scripts/check-core.py` 三套隔离测试通过，含 1024 维空间重建、错误维度拒写、切换回退、过期修订拦截和失败降级。
- 默认保留 256 维 Mock。仅自审，未推送本次变更。未调用云端、未验证真实模型质量或费用，供应商尚未确定。下一项 AI-002B 用回环替身验证 Chat。

## AI-002B 本地 ChatModel 与结构化分析 · DRAFT DELIVERED

- 2026-12-13，dev 的 `3a9941c` 加本地 AI-002A。新增 AnalysisModelConfiguration、ChatAnalysisModel、FixtureChatModel、LoopbackFixture、ChatAnalysisModelTest 和 chat_fixture.py。更新 AnalysisModel、MockAnalysisModel、AnalysisService、AnalysisWorker、BgeM3EmbeddingModel、check-core.py、check-mock-analysis.py、AlertAnalysis.tsx、README、AI-002 计划、本进度与[学习笔记](learning/ai-002b-chat.md)。
- `(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 28 项通过，`python3 backend/scripts/quality-report.py` 行 30.64%、分支 35.09%。`python3 backend/scripts/check-core.py` 四套通过，含 Chat HTTP 请求检查、伪引用、篡改统计、工具调用、429、旧记录读取、过期提示词跳过和撤回后隐藏生成结果。`(cd frontend && bun run build)` 通过，主包 763.79 kB 警告。
- 默认 Mock 未变。仅自审，未推送、未跑本次远端 CI 和浏览器联调，未调用真实模型。当前敏感样例过滤与 429 通用失败处理不足以放行真实数据。下一项 AI-002C 处理出站门禁、预算账本及运行诊断。

## ENG-002A CI 耗时优化 · DRAFT DELIVERED

- 2026-12-13，基于 dev 的 `9997e09`。AI-002A/B 已推送并合入 main 的 `e649e2a`，两个分支的 CI 均通过，main 首次下载 Maven 失败后重跑成功。
- 关联 NFR-ENG-02、AT-10。调整 .github/workflows/ci.yml、backend/scripts/check-core.py、[ENG-002 学习笔记](learning/eng-002-ci-baseline.md) 与本进度。启用 Maven、Wrapper 和 Trivy 缓存，四套隔离测试双并发，CI 使用 PostgreSQL 19 + pgvector 1.0.0 服务容器，开发环境保留原生启动。业务 API、模型出站和扫描范围不变。
- `actionlint .github/workflows/ci.yml`、`(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 28 项、`python3 backend/scripts/check-core.py` 四套通过，套件总耗时 21.0 秒。模拟失败汇总与端口映射通过。仅自审，容器启动、冷暖缓存及远端耗时以本次 PR 运行记录为准。下一业务任务 AI-002C。

## UI-002 全站视觉调整与 Mock 分析页 · DRAFT DELIVERED

- 2026-12-13，基于 `dev@27fed0d`。更新 `frontend/index.html`、路由、共享样式、登录、告警、导入、日志、知识库及分析组件。新增 `frontend/tests/analysis-display.test.ts`，同步 README 与[学习笔记](learning/ui-002-mock-workspace.md)。维持现有 API、数据库、依赖和默认本地 Mock。
- 告警中心可导入样本、按严重度筛选并查看规则阈值。受保护的 `/analysis` 使用当前会话的告警列表，复用调查抽屉的提交、轮询及历史流程。展示模型与提示词版本、含排队的总耗时、窗口统计、证据和知识引用。仅用户操作触发导入与分析。
- `(cd frontend && bun test && bun run build)` 通过 4 项测试、9 个断言和生产构建。Vite 仍提示主 JS 约 773 kB。临时 Chrome 自动化在 1280×840 和 390×844 视口联调 Spring Boot、隔离 PostgreSQL 19.0 和 pgvector 1.0.0，9 个迁移成功。登录退出、SSH/Nginx 导入、告警证据、重分析与历史、日志过滤及时间校验、共享知识索引和引用、无效链接、详情 503 后重试通过。未发现页面级横向溢出。
- 仅自审，待负责人确认。未写入开发库，未调用真实模型，未运行远端 CI 或生产监控。后续业务任务为 AI-002C。

UI-002 已推送 `dev@0264db4`，[Core CI #7](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/49064080800) 通过。

## AI-002C 出站控制与可靠性 · IN PROGRESS

- 2026-12-13，基于 `dev@0264db4`。首批覆盖本机 HTTP 替身，未切换云端或更改公共 API。新增 V010、`model/FixtureLedger`、`FixturePrivacy`，更新 LoopbackFixture、Chat 与知识索引和查询调用链、单测及回归脚本。见[学习笔记](learning/ai-002c-fixture-ledger.md)。
- `(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 通过 29 项。`python3 backend/scripts/check-core.py` 四套通过，22.8 秒，PostgreSQL 19.0、pgvector 1.0.0、10 个迁移。覆盖并发日额度、月额度拒绝、未知结算、429、受限重试和最小日志诊断。本批仅自审，待独立评审。
- 本地计量按合成载荷字节。下一步补全 Token 上限、定价与用量合同、异常对账和来源资格验证，真实网关、实际成本和真实调用仍待授权。

## AI-002D Workers AI 受控评估 · Stage A · DRAFT DELIVERED

2026-12-13，基于干净的 `dev@a75d893`。负责人已选 Workers AI Free、BGE-M3 和 GLM-4.7-Flash，付费上限 0 USD。仅自审，待独立评审及验收。实际调用、索引和质量评估未授权。本次仅授权提交并推送到 dev，未合并、部署或更改 Cloudflare 资源。

- **实现与接口**。新增 evaluation/cloudflare 的非 Web 入口、固定 HTTPS 传输、回执解析、事务账本和场景执行器，model/cloudflare/Scenario 固化合成场景与计价版本。新增 CloudflareEmbeddingPort、CloudflareChatProbe；FixtureChatModel 迁为 CompatibleChatModel。复用别名与事实校验。更新 AnalysisRepository 零行诊断和 FixtureLedger 跨月分钟窗口，保持普通业务 Mock 和现有 API。
- **数据库与出站**。新增 V011 非活动空间、cloudflare_usage 和 cloudflare_reconciliation，未修改 V001–V010。用独立短事务预留和结算，异常暂停，支持凭证复核。固定输入、终端确认、一次性审批场景、禁止重定向和代理。真实分词与推理费用上界仍未确认，禁止普通业务出站。
- **验证**。`python3 backend/scripts/check-toolchain.py` 通过，Python 3.15.3、Maven 3.9.11、Java 25.0.2。`(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 37 项通过，含原 29 项。`python3 backend/scripts/quality-report.py` 行 31.83%、分支 35.63%，不含集成 JVM。保留已有 common → model 审查提示，本次评估入口无反向依赖。
- **回归**。`python3 backend/scripts/check-core.py` 原四套通过，22.0 秒，PostgreSQL 19.0、pgvector 1.0.0、11 个迁移。另行通过本机 HTTP 兼容、V010 升级、跨 JVM 余额抢占、超额冻结、确认用量为零仍阻止当日免费额度耗尽后的新请求、无终端拒绝启动。测试使用临时库。前端 `bun test` 4 项和 `bun run build` 通过，仍有主包体积提示。远端 CI 未运行。
- **文档和后续**。更新 README、架构、数据库、ADR-001/004、AI-002 计划、配置样例与 AI-002B 链接。参阅[配置与 Stage B 授权清单](AI-002D-CLOUDFLARE.md)、[学习笔记](learning/ai-002d-cloudflare.md)、[评估模板](evaluation/ai-002d-template.md)。仅实现本机诊断，未验证真实 HTTPS、质量、Cloudflare 账户余量或生产监控。Stage B 需另行批准，Stage C/D 继续待验。

## AI-002D · Stage B · IN PROGRESS

2026-12-13，基于 `dev@72a2d27`。负责人授权最小合成验证、BATCH 对账及剩余两次 GLM 验证。三次请求均已执行，无重试，结构化分析未通过。详见[实测与核账记录](evaluation/ai-002d-stage-b.md)。

- **Embedding 与对账**。BGE-M3 批量结果为 2 × 1024 维，缺少可用的 usage。按 UTC 时间、模型、唯一调用和当日增量复核，向原账本追加 0.021491759 Neurons 复核凭证，保留原 UNKNOWN，不重发。修复后仅对匹配模型的缺失或 null 用量允许向量校验，保留冻结直至核账。完整向量校验仅本地复现。
- **GLM**。发送两次固定合成请求，按 128 和 2000 Token 限制输出，请求关闭额外推理。PING 返回预期 JSON，ANALYSIS 返回 HTTP 200、stop 且已结算，未通过业务校验。未保存原文，无法定位本次具体字段。没有向 Web、异步任务或 CI 放开真实调用。
- **实现与安全**。更新 Receipt、ProbeExecutor、CloudflareLedger、CompatibleChatModel 及本地替身。实测后在 AnalysisOutputValidator 和 CloudflareChatProbe 增加固定校验原因分类。保持引用、事实、工具调用和授权校验。更新配置说明、数据库文档、ADR-001 和学习笔记。已自审，未独立评审。
- **回归**。`(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 40 项通过。`python3 backend/scripts/check-core.py` 四套集成通过，22.1 秒，另通过本机 Cloudflare 契约与账本检查。覆盖无回执、重复 index、复核与重放、工具调用、错误脱敏。未运行远端 CI。
- **下一步**。离线改进分析输出契约和提示词，另行授权后验证新版本。未授权 Stage C/D 或普通业务真实调用。

## AI-002D · Stage B · GLM v2 · IN PROGRESS

2026-12-14 悉尼时间，`dev@72a2d27` 加本地变更，关联 FR-AI-03/04、NFR-COST-01、AT-06/07。仅授权离线验证通过后的一次合成分析，已执行。详见[评估记录](evaluation/ai-002d-stage-b.md)。

- **实现**。新增 GlmAnalysisPrompt，更新 CloudflareChatProbe、Scenario、cloudflare_fixture.py 和对应测试。限定 SSH 无知识模板，要求单条引用和原样局限。预留输入 3072、最大输出 768 Token。保持 Mock、回环 v1 和业务 API 不变。
- **验证**。`(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 42 项通过。`python3 backend/scripts/check-core.py` 四套集成及本地账本专项通过后发出一次 GLM 请求。HTTP 200，输入 385、输出 400 Token，11.579 秒，回执已结算。顶层 JSON 结构未通过 FIELDS 校验，未采纳结果，未重试。
- **诊断与限制**。实测后更新 AnalysisOutputValidator 及测试，增加无正文的字段差异诊断。最终离线复跑 43 项、四套集成及专项通过。旧响应未留存，不能还原具体键。仅自审，未运行远端 CI。继续保持普通业务 Mock，Stage C/D 未授权。
- **下一步**。离线评估如何减少模型需要生成的固定字段，保留服务端事实核验和引用约束。任何新推理需单独授权。

## AI-002D-E · 确定性组装与离线回放 · Stage A DONE

2026-12-14，开发前核对本地和 GitHub `dev@406634c` 一致，工作区干净。对应 FR-AI-03/04/05、NFR-COST-01、NFR-SEC-03、AT-06/07。Stage A 仅授权本地实现。后续单次授权见下节，Stage C TODO。保留 v1/v2 原始失败结论。

- **架构与接口**。GlmAnalysisPrompt 切到 glm-ssh-assessment-v3。ModelAssessment、ModelAssessmentValidator、AnalysisAssembler 和 CloudflareChatProbe 组成十字段模型契约、可信事实组装和 11 字段业务复验。CompatibleChatModel 复用响应解析，AnalysisOutputValidator 只共享差异诊断。无迁移、前端契约变更或普通业务真实出站。
- **安全与可观测性**。CloudflareSmoke、CloudflareTransport、ProbeExecutor、Receipt 增加受限保存和受控诊断。ChatCapture、CaptureFiles 和 ChatReplay 提供默认关闭的本地响应保存与独立回放。保留原 CloudflareLedger 和无回执保护。更新 .gitignore、backend/.env.example，验证根目录和 backend 的调试文件均被忽略。测试只写临时合成文件，CI Artifact 清单不包含该目录。
- **额度**。Scenario 预留输入 2048、最大输出 640 Token，按原快照预留 34.56 Neurons。最终请求 1458 字节，示例 469 字节。无真实请求、计费、响应或延迟数据。单次真实验证另行审批，不重放旧授权。
- **验证**。`(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 53 项通过。`python3 backend/scripts/check-core.py` 四套通过，21.5 秒，PostgreSQL 19.0、pgvector 1.0.0、11 个迁移。另通过本地 HTTP、独立 JAR 回放、429、失败结算、文件写入故障、跨 JVM 预算竞争。更新 cloudflare_fixture.py、check-core.py 和对应 JUnit/CloudflareChecks，v2 模板仅保留为测试样本。前端 `bun test` 4 项和 `bun run build` 通过，仍有主包超过 500 kB 的提示。
- **评审与后续**。已自审，未独立评审或运行远端 CI。语义可信度仍待人工评估，保存需要 POSIX 权限和安全目录句柄。更新 README、架构、ADR-004、AI-002 计划、[运行说明](AI-002D-CLOUDFLARE.md)、[评估记录](evaluation/ai-002d-stage-b.md)和[学习笔记](learning/ai-002d-deterministic-assembly.md)。继续推进 LOG-003A 和 AI-003。

## AI-002D-E · Stage B DONE · 单次 GLM v3 验证

2026-12-14 悉尼时间，基于 dev@406634c 和 Stage A 本地验证 JAR。负责人明确授权 1 次 GLM 合成 SSH 分析及本地保存。未重试，未调用 PING 或 Embedding。详见[评估记录](evaluation/ai-002d-stage-b.md)。

- **验证**。HTTP 200，273 输入、113 输出 Token，2.153 秒，按回执估算 5.6147 Neurons。模型十字段契约、Java 组装、最终 11 字段业务校验均通过。原账本 SETTLED / VALID。
- **回放与隐私**。用无云凭据、无数据库连接的 ChatReplay 按原版本回放，返回 VALID。核对三个文件及权限，git check-ignore 全部匹配。只更新 README、配置说明、ADR-004、进度、评估、学习及计划文档。未提交原文，未启用普通业务出站。
- **限制**。一次合成样本不能证明语义可靠性或平均费用。现有授权已用完。[Stage C 六例计划](plans/AI-002-Real-LLM-Integration.md)后续另行获批，见下节。当前优先 LOG-003A 和 AI-003。

## AI-002D-E · Stage C DONE · 六例小规模评估

2026-12-14，基于 dev@f9afdae。关联 FR-AI-03/04/05、NFR-COST-01、NFR-SEC-03、AT-06/07。负责人批准六个合成 SSH 案例。详见[结果和用量](evaluation/ai-002d-stage-c.md)、[学习笔记](learning/ai-002d-deterministic-assembly.md)。

- **实现和边界**。Scenario、CloudflareChatProbe 与 ChatReplay 将固定窗口绑定到案例版本，CloudflareLedger 复用 V011 的 ANALYSIS 唯一约束。ProbeExecutor 和 CloudflareSmoke 仅在校验成功后传递 SshReview 的枚举、别名和布尔信号。无迁移、无普通业务出站、无新增响应原文留存。
- **本地验证**。更新 ModelAssessmentTest、CloudflareChecks 和 cloudflare_fixture.py。backend 下执行 `./mvnw -o -B -ntp -Pcoverage verify`，54 项通过。根目录执行 `python3 backend/scripts/check-core.py`，四套回归与 Cloudflare 合同、账本专项通过。覆盖出站字段、字节数、采样计数、E20 越界、同一审批防重和分案例回放。
- **实测**。C1 复用 Stage B，C2 至 C6 各一次，新增输入 1479、输出 598 Token，29.9017 Neurons，Workers AI Analytics 逐笔对账通过。六例结构全部通过，耗时中位数 2314.5 ms，最大 11350 ms。零重试。
- **限制与后续**。频度提高时评级反降，全部引用 E1。只做自动信号检查和自审，未做独立人工语义评分，未运行前端和远程 CI。保留 Mock，暂不扩大调用。优先 LOG-003A、AI-003。

## LOG-003A · IMPLEMENTED · 本地验证完成，待独立评审及负责人验收

2026-12-14，dev@df88b17，开发前与 origin/dev 一致，工作区干净、仅当前工作树、未发现开放 PR。关联 FR-LOG-02/05、FR-DET-02/04/05、DR-02/03、NFR-REL-01、AT-02/03/10。参见[实施计划](plans/LOG-003-Detection-Queue-and-Ingestion-Idempotency.md)、[ADR-003](adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md)、[学习笔记和 SQL](learning/log-003a-detection-queue.md)。

- **Stage A**。新增 V012、ImportRequest、接收事务与回执。SSH JSON、SSH 文本、Nginx 文本支持可选 UUID，主体、路由、来源隔离。同键同摘要返回同批次，冲突 409。全拒绝或全重复批次照常按序完成。已验证任务插入故障返回 503，事件和序号一并回滚。空库及 V009 → V011 合成旧库 → V012 均通过。
- **Stage B**。DetectionWorker、DetectionQueue、DetectionPolicy、DetectionRepository 及 resources/sql/detection 实现两个独立消费者、来源队首、15 秒租约与 60 秒上限、三次尝试、阻塞和审计重试。窗口与分析证据只读 COUNTED。日志带四态，固定规则不变。验证并发重复请求、跨 JVM 抢占、旧租约、最终写入零行回滚、迟到和未来时间边界。
- **Stage C**。更新 demo API、认证匹配、前端 ingestion 和 logs、check-*.py、QA 评估入口和测试。HTTP 200 表示接收成功。批次本人或管理员可查，管理员 POST 重试需要 CSRF。导入、重试原请求、按 ID 查询及有界轮询分开。完成刷新告警和日志。默认 check-core 覆盖新增专项。
- **验证**。check-toolchain.py 通过。backend 运行 `./mvnw -o -B -ntp -Pcoverage verify`，57 项通过，零跳过。根目录 `python3 backend/scripts/check-core.py`，PostgreSQL 19.0、pgvector 1.0.0、12 个迁移，9 套 37.9 秒，另有 Cloudflare 本机替身与账本专项通过。frontend 运行 `bun test` 9 项通过，`bun run build` 通过，主 JS 776.39 kB 有体积警告。git diff --check 通过。
- **观测与自审**。记录任务、来源、批次、排队耗时、尝试、处理耗时、事件分类、租约丢失与来源阻塞。空队列探测 0.046 ms，2 万条背景事件下窗口索引查询 0.043 ms。自审核对锁顺序、授权版本、条件写入和失败回滚。无真实云调用。未做浏览器端到端、独立评审、远程 CI、正式压测及开发库升级。
- **后续**。优先 AI-003，使用 AlertChange 的告警 ID 和计数在完成事务写 Outbox。ANO-001B 另需覆盖证明。LOG-003B 再增加机器身份与稳定采集位置。保留 12 月 22 日冻结和 29 日交付目标。

## REV-003 · DRAFT DELIVERED · 本地验证通过，待独立复审与负责人验收

2026-12-14 · dev@30eccb4。追踪 FR-LOG-02/05、FR-DET-02/04/05、FR-AI-01/09、NFR-REL-01。Claude 已审 LOG-003A，本轮仅自审。[逐项证据与影响](plans/REV-003-Reliability-Hardening.md) · [学习笔记与练习](learning/rev-003-reliability-hardening.md)

- **A** 追加 V013/V014，更新 DetectionQueue、DetectionWorker、sql/detection、check-auth、check-demo、check-detection。V012 合成库 5 条正常事件误判迟到，迁移后新批次计入 5 条并更新 1 条告警。旧结果不变。双连接来源锁由 20015 ms 后丢租约变为 2043 ms 回滚释放。第三次取消返还、断连保守处理和陈旧写入拒绝通过。
- **B** WorkerPool 隔离三类任务，AnalysisWorker、LeasePulse、AnalysisRepository 和 sql/analysis 负责续租、权限和完成保护。check-mock-analysis 及 ReliabilityChecks/AnalysisLeaseChecks 验证隔离、抢占、截止及保存前撤权。日志可追踪等待、租约丢失、回滚原因和停机超限，容量和线上指标待 PERF-001/OBS-001。
- **C–D** 更新前端 ingestion、query-client、router、HTTP 客户端和 batch.test.ts。导入键、管理员重试和状态 GET 分离。拆出 IngestBatchRepository、DetectionTaskRepository，保留服务层事务。更新架构、数据库、ADR-003、两份计划与工程规范。
- **E** 根目录 python3 backend/scripts/check-toolchain.py 通过。backend 运行 ./mvnw -o -B -ntp -Pcoverage verify，63 项通过，0 失败、错误或跳过。python3 backend/scripts/check-core.py 在 PostgreSQL 19.0 + pgvector 1.0.0 验证 V001–014，9 套 38.7 秒，另有 REV003_PASS 和 Cloudflare 本地合同与账本通过。frontend 运行 bun test 13 项通过、bun run build 成功，主 JS 778.35 kB 体积警告。python3 backend/scripts/check-browser.py 两种 Chrome 视口通过。[复测方法](engineering/QUALITY_STRATEGY.md)
- **修正与限制** 初轮测试包名、合成快照缺字段、浏览器账号初始化时序及缓存新鲜度测试设置均已修正并复测。没有升级现有用户库、真实模型请求、远程 CI 或部署。R-2 已获批准，历史重放仍需单独审批。AI-003 下一步在 Mock 模式验证 Outbox、去重和授权。

### REV-003 R-2 · 已获批准并完成本地验证

2026-12-14 · FR-DET-02/05、AT-03。DetectionPolicy 和 DetectionQueue 采用每条 COUNTED 的 min(eventTime, ingestedAt) 推进水位，原时间分窗和五分钟容差保持不变。V015 以相同算法核对旧水位，单独审计下调。更新 ADR-003、[数据库升级说明](DATABASE.md)和[学习案例](learning/rev-003-reliability-hardening.md)。

- DetectionPolicyTest、DetectionChecks、check-detection.py 验证事件排列、未来时间边界及同源跨批次时钟偏差。两批各 5 条全部计入，分别更新两个原始窗口。ReliabilityChecks 验证 V014 → V015，6 个来源仅 1 个下调，并列最大值、空值、V013 修复结果保留。越界审计写入被拒。
- 复跑上节命令。工具链、Maven verify 64 项、Bun 13 项、前端构建、15 个迁移、9 套集成（38.9 秒）、REV003_PASS、Cloudflare 本地专项及桌面与移动视口均通过。保留前端体积警告。未操作现有数据库或重算历史结果。待 PR 复审，下一步 AI-003。

## AI-003 · DRAFT DELIVERED · 2026-12-14

- **基线与范围** 本地新 dev 由 4fca59e 快进到 origin/main 的 446909e（PR #8），开始时工作区干净。核对时远端无 dev 引用。按 UC-05、FR-AI-01/09、DR-09、AT-12 实现固定规则的本地自动分析。统计信号和真实云端仍属后续边界。
- **实现** V016、DetectionQueue、DetectionTaskRepository、analysis-intent.sql 让告警、意图和批次完成原子提交。IntentWorker、AutomationService、AutomationRepository 按版本、证据交集、显著变化和冷却调度。AnalysisRepository 与 AnalysisWorker 复用有界租约、准入控制、内部检索和结果校验。决策见 [ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)、[架构](ARCHITECTURE.md)和[表契约](DATABASE.md)。
- **接口与权限** ADMIN 使用 GET /api/v1/analysis-policies 和 PATCH /api/v1/analysis-policies/1，写入需 CSRF、版本及权限复核。默认关闭。AutomationPanel、AlertAnalysis、analysis-api、批次刷新支持策略、最近调度、自动或人工历史及 parentId。自动身份无登录权限，工作器只允许本地 Mock，受限知识和已撤回引用不可见。
- **测试** 根目录 python3 backend/scripts/check-toolchain.py 通过。backend 下 ./mvnw -o -B -ntp -Pcoverage verify 通过 66 项，失败、错误和跳过均为 0。根目录 python3 backend/scripts/check-core.py 在 PostgreSQL 19.0 与 pgvector 1.0.0 验证 16 个迁移和 10 套集成（48.1 秒），另有可靠性、Cloudflare 本地合同与账本专项通过。frontend 下 bun test 13 项通过，bun run build 成功，主 JS 783.64 kB 体积警告。首次浏览器定位匹配两个同名链接，修正为主导航后 python3 backend/scripts/check-browser.py 在 1440×920、390×844 均通过。git diff --check 通过。
- **自审与诊断** check-automation.py、check-mock-analysis.py、DetectionChecks、AnalysisLeaseChecks 覆盖并发重放、跨窗关联、策略冲突、超限、回滚、在途停用、重分析关联和撤回。失败日志仅输出意图 ID 和异常类型，决策表可追溯重试和跳过原因。单租约与单策略指针简化并发控制，未做容量和多机压测，尚无生产监控。
- **限制** 本次为本地实现与自审，未提交或推送、未运行远端 CI、未升级现有用户库、未调用真实模型。真实请求的额度和 UNKNOWN 对账仍需独立验收。[学习笔记](learning/ai-003-automatic-analysis.md)。后续 ANO-001A 实现 Java Z-Score 离线基线。

## REV-004 · Stage A · DRAFT DELIVERED · 2026-12-14

- **交付** 基于 dev `cb5148a`，仅新增[审计表与实施计划](plans/REV-004-Java-25-Virtual-Threads.md)、[ADR-011 提案](adr/ADR-011-Virtual-Thread-Execution.md)、[学习笔记](learning/rev-004-virtual-threads.md)并更新此记录。未修改生产代码、配置或测试源码。
- **实测** 根目录 `python3 backend/scripts/check-toolchain.py`、backend 下 `./mvnw -o -B -ntp -Pcoverage verify`（66 项全过）和根目录 `python3 backend/scripts/check-core.py`（PG 19.0、pgvector 1.0.0、16 个迁移、10 套集成 48.1 s、REV-003 与本地账本专项）通过。[原提交 CI](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/49224399603) 两项成功。临时双配置探针验证 Boot 开关作用于 HTTP 和默认执行器，四组共五个手工消费者仍为平台线程。
- **评审点** 维持 2/1/1/1 并发、先取得容量再领取、原事务和租约边界，建议每轮使用独立虚拟线程，统一关停。负责人随后批准在 10 个连接中保留 1 个给分析续租。索引等锁跨期需实测。当前仅自审，无新 CI、真实模型、基准压测或后端镜像验证。已获准进入 Stage B。

## REV-004 · Stage B · DRAFT DELIVERED · 2026-12-14

- **范围** 基于 dev 的 `cb5148a`，保留 Stage A 文档。SecurityLogAnalyzerApplication 和 application.properties 开启 Web 虚拟线程及保活，非 Web 入口关闭保活。WorkerPool 每槽独立错峰，每轮新建虚拟线程，通过准入检查后才领取。WorkerLifecycle 协调四组五槽关停，按组宽限取消并核对退出。事务、SQL、权限、业务接口及 2/1/1/1 限额不变。
- **验证** WorkerPoolTest 扩至 11 项，RuntimeChecks 与 check-core.py 增加打包 HTTP、默认执行器、SQL 资源、关停及非 Web 退出。首次打包回归因线程上下文类加载器丢失而失败 8 套，双 JAR 复现后显式指定应用加载器，继续禁用线程变量继承。根目录 `python3 backend/scripts/check-toolchain.py` 通过，backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 75 项全过，根目录 `python3 backend/scripts/check-core.py` 通过 10 套集成（49.6 s）、16 个迁移、REV004、REV003 及 Cloudflare 本地专项。
- **自审与后续** [架构](ARCHITECTURE.md)、[决策](adr/ADR-011-Virtual-Thread-Execution.md)、[计划与证据](plans/REV-004-Java-25-Virtual-Threads.md)、[学习笔记](learning/rev-004-virtual-threads.md)已更新。未提交、推送、调用真实模型或运行新 CI。独立评审、性能和容器验证待办。Stage C 实施 9+1 连接隔离、心跳与 Embedding 清理，复现索引等锁跨期风险。

## REV-004 · Stage C～E · IN PROGRESS · 2026-12-14

- **Stage C** 负责人批准后，AnalysisRenewal 和 RenewalCapacity 在总预算内预留独立续租连接。LeasePulse 串行续租、锁外中断与限时退出。EmbeddingInvoker 每调用独立虚拟线程，调用真正退出才释放许可。确认向量索引等待行锁后会复活已到期租约，已在 renew、ready 和 fail 中统一锁后校验。未改变模型、成本、规则或表结构。
- **Stage D** RuntimeMeters 及四组 Worker 增加低基数指标。check-core.py、RuntimeChecks、RenewalChecks、check-index-fence.py 及相关单测验证满池续租、超时恢复、失权、关闭和取消。bench-workers.py 与 BenchmarkProbe 完成 16 次短测。正常档新版检测 p95 两轮均值约 256 ms，饱和档积压后排空，进程退出比旧版慢约 0.3 s。JFR 与新旧版本回退演练通过。详见[测量与限制](evaluation/rev-004-runtime.md)。
- **运行证据** `python3 backend/scripts/check-toolchain.py` 通过。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 82 项全过，`python3 backend/scripts/check-core.py` 在 PostgreSQL 19.0 和 pgvector 1.0.0 下通过 16 个迁移、10 套集成（49.1 s）及专项。frontend 下 `bun test` 13 项全过，`bun run build` 成功，主包 783.64 kB 警告保留。`python3 backend/scripts/check-browser.py` 两视口通过。未调用真实模型。
- **Stage E** 更新 README、[架构](ARCHITECTURE.md)、[ADR-011](adr/ADR-011-Virtual-Thread-Execution.md)、[计划](plans/REV-004-Java-25-Virtual-Threads.md)、[学习笔记](learning/rev-004-virtual-threads.md)和运行报告。已自审并修复打包类加载器、索引超期和自动分析映射问题。独立评审、负责人验收、容器化验证及完整持续压测仍待办。未部署。

## AI-003 与 REV-004 · 合并记录 · 2026-12-15

经负责人授权，[PR #9](https://github.com/disi11usion/ai-security-log-analyzer/pull/9) 将 `cb5148a`、`6c4ba7d` 合入 main，合并提交 `a2bfa3f`。[PR 检查](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/49291815011)和 [main 检查](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/49292386742)的前端及后端 PostgreSQL 均通过。独立评审及 REV-004 持续压测和容器验证仍待办。

## ANO-001A · DRAFT DELIVERED · 2026-12-15

- **范围与契约** 本地 dev 基于 `a2bfa3f`，对应 FR-ANO-01/02、DR-08 与 AT-11 的离线部分。`anomaly` 包新增 BaselinePolicy、CountWindow、ZScore。仅用 COUNTED 事件最小投影和合成覆盖，按 UTC 窗口统计 SSH 失败、HTTP 请求、HTTP 4xx。显式指定来源、策略、计算时点与修订，返回历史快照、统计量和判断。缺失、不完整、样本不足或零方差时分数为空。无表、API、前端或告警路径变更。
- **验证** 新增 CountWindowTest、ZScoreTest 和 AnomalyReplayTest。根目录 `python3 backend/scripts/check-toolchain.py` 通过。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 共 94 项全部通过，含 12 项新测试。JaCoCo 的 anomaly 包行 112/112、分支 121/130。`python3 backend/scripts/quality-report.py` 确认新增模块仅依赖 log，保留已有 common → model 提示。根目录 `python3 backend/scripts/check-core.py` 在 PG 19.0、pgvector 1.0.0 下通过 16 个迁移、10 套集成（49.9 秒）及 REV-003、REV-004、离线账本专项。
- **自审与限制** 复核跨来源、未来修订、零窗、重复和大整数边界。输出合成回放结果及跳过原因，未记录原始日志，未调用云端。更新 README、[架构](ARCHITECTURE.md)、[ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)和[学习笔记](learning/ano-001a-z-score.md)。仅本地验证，未提交推送，待独立评审及负责人验收。无线上指标、性能及准确率结论。
- **后续** ANO-001B 实施覆盖与修订持久化、证据、统一告警、AI-003 调度和基础标签评估。LOG-003B 提供真实采集覆盖。冲刺计划将 SRS 中的 4xx 比例和不同 IP 数列为 P2，保留待办。

## ANO-001B · DRAFT DELIVERED · 2026-12-15

- **范围与契约** 本地 dev 基于 `a2bfa3f` 及 ANO-001A 工作区。对应 FR-ANO-01～04、DR-08、FR-AI-09、AT-11 的三项计数。新增 V017、AnomalyDetector、AnomalyQuery、AnomalyController 及 SQL。DetectionQueue 在同源完成事务下存储覆盖、窗口、历史、结果和证据，接入告警与 AI-003。仅 ADMIN、ANALYST 可读统计列表和详情，普通导入无权声明覆盖。前端告警与分析工作区展示来源级评分和修订。
- **自审与验证** 修复无合格事件的旧库回归问题，补充多页和回滚重试。根目录 `python3 backend/scripts/check-toolchain.py` 通过，backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 共 94 项通过。根目录 `python3 backend/scripts/check-core.py` 通过 17 个迁移、11 套集成（53.9 秒）及 REV-003、REV-004、离线账本专项。check-anomaly.py 覆盖跨 IP、共享证据、缺失、迟到、重放及跨 64 窗边界。故障注入在检测完成时回滚，第二次成功只保留 65 个首版窗口与一个分析意图。`python3 backend/scripts/quality-report.py` 报告 JUnit 行覆盖 39.84%、分支 42.60%，不含单独 JVM 的集成覆盖。已有 common → model 提示保留。
- **页面验证** frontend 下 `bun test` 13 项通过，`bun run build` 成功，主包 785.05 kB 警告保留。根目录 `python3 backend/scripts/check-browser.py` 验证 1440×920 与 390×844 视口的统计告警、证据、原有重试及权限隔离。
- **运行与质量** 记录 ANOMALY_EVALUATED 窗口数、告警变化数及耗时，核心回归将留出指标与延迟汇总至 core.txt。合成 SSH 留出 16 窗，TP 2、FP 1、TN 12、FN 1，F1 为 0.667。[评估与失败案例](evaluation/ano-001b.md) · [学习笔记](learning/ano-001b-statistical-detection.md) · [物理设计](DATABASE.md) · [架构](ARCHITECTURE.md) · [ADR-006](adr/ADR-006-Automated-Security-Analysis-and-Statistical-Anomaly-Detection.md)。
- **限制与下一项** 只在隔离库验证，未修改用户数据库、调用真实模型、提交推送或运行新 CI。独立评审和负责人验收仍待办。LOG-003B 接入机器凭据、增量采集和真实覆盖，补测持续事件到告警的延迟。HTTP 指标质量评估及 P2 指标未完成。

## DATA-001 公开日志测试样本 · DRAFT DELIVERED · 2026-12-14

- **范围** 分支 `data/public-log-samples`，基于 dev@27f9284。新增 [datasets/logs](../datasets/logs/README.md)：脱敏后的 Loghub OpenSSH 2k（2,000 行）、Elastic examples Nginx 节选（1,200 行）和一份合成请求洪泛样本（409 行），配套固定上游版本与哈希的构建脚本、manifest 和许可声明。未改动生产代码、迁移或前端。
- **验证** `./mvnw -B -ntp test` 共 97 项通过，其中新增 PublicLogSamplesTest 3 项，用生产解析器和 DetectionRule 重算告警窗口，结果与独立 Python 计算一致。新增 `backend/scripts/check-public-samples.py`，在 PostgreSQL 18.7 + pgvector 0.8.6 空测试库上回放三份样本：计入 518 / 1,200 / 409 条，迟到与未来事件均为 0，固定规则告警 13 + 4 + 1 条与 manifest 一致；重复运行命中同一批次。该环境低于项目基线 PG 19 / pgvector 1.x（PG 16 因不支持 `RETURNING old` 无法运行检测）。check-core.py 和 CI 未运行。
- **限制** 统计检测需要 LOG-003B 的覆盖证明，样本只验证固定规则。Loghub 许可限研究或学术用途，商业化前需复核。SecRepo、Zenodo 数据因网络不可达未纳入。
- **后续** 负责人评审许可与脱敏后决定是否合入；可考虑将 check-public-samples.py 接入 check-core.py。[学习笔记](learning/data-001-public-log-samples.md)

## KB-003 · DRAFT DELIVERED · 2026-12-14

- **范围** 基于 dev 的 `27f9284`，分支 `kb/kb-003-attack-owasp-expansion`。新增 7 个可导入文件（185,916 字节）：MITRE ATT&CK v20.1 的 5 组技术（T1110、T1078、T1021.004/T1133、T1595/T1190、T1498/T1499，对应 RULE-SSH-001、RULE-HTTP-001/002 和 Z-score），以及 OWASP Logging Vocabulary 和 Multifactor Authentication 两份速查表。新增 `tools/convert_attack.py`、`tools/convert_owasp.py`，从固定提交和 SHA-256 确定性生成。manifest 用 `batch: KB-003` 标记，`check-knowledge-corpus.py` 增加 `--phase kb003`，原有 41 文件基线和 QA 消融保持不变。
- **许可** ATT&CK 按 MITRE 使用条款复制，每个文件保留版权声明并附许可原文，校验器新增 `MITRE-ATTACK-TERMS` 并检查声明存在。OWASP 为 CC BY-SA 4.0。OWASP Top 10:2025（仓库 LICENSE 与站点声明不一致）和 NIST SP 800-61r3/800-92（境外再分发未确认）未导入。[筛选记录](../datasets/knowledge/QUALITY_REVIEW.md)
- **验证** `python3 datasets/knowledge/tools/validate_corpus.py` 通过：50 个导入文件，其中 7 个未计数。两个转换脚本重跑后哈希一致。删除 MITRE 声明的负例按预期失败。未运行 Java HTTP 导入（准备环境只有 Java 21，无 pgvector 库），分块数和检索效果未测。
- **后续** 负责人用隔离库运行 `check-knowledge-corpus.py --phase kb003 --record-counts` 回填分块数，再用冻结评估集对比 KB-003 前后的检索指标。

## 修订后的开发路线

以下基线已经交付本地路径，历史任务保留：

| 任务 | 交付范围 | 主要依赖 |
|---|---|---|
| KB-002 · Embedding and Semantic Retrieval | Embedding 适配、模型空间、pgvector 检索、内部接口和人工搜索 | KB-001、KB-001A、V002/V006、ADR-004/005/006。[完整实施指令](plans/KB-002-Embedding-and-Semantic-Retrieval.md) |
| AI-001 · Evidence Builder and Mock RAG Analysis | 证据版本、自动构建检索输入、Mock 分析和引用契约 | KB-002 内部接口和当前规则/告警证据 |
| QA-001 | 混合检索和证据、引用校验 | KB-002、AI-001。[实验结果](evaluation/qa-001-results.md) |

按 [两阶段开发计划](plans/REV-002-December-Two-Stage-Sprint.md)推进。REV-002、ENG-001/002、AI-002A/B/C/D、LOG-003A、REV-003、AI-003、REV-004、ANO-001A/B 的交付和待验项见上方记录，其余新切片为 **TODO**。AI-002 与 ANO-001 保留总任务编号，分别拆为 A/B/C/D 与 A/B。ENG-003 的协作规范融入每个任务。

| 计划里程碑 | 任务链 | 验收依据 |
|---|---|---|
| 2026-12-22 · Feature Complete | ENG-001 → ENG-002 → AI-002A/B/C → LOG-003A → REV-003 → AI-003 → ANO-001A/B → LOG-003B → ALT-001 → REP-001 → CORE-001 | 在隔离库用合成数据验证持续采集、两种检测、自动分析、调查、看板及 Markdown 报告。真实模型待授权时采用 Mock，并单列待验内容 |
| 2026-12-29 · Release Ready | OBS-001/002 → PERF-001/002 → CF-001（P2） → DEP-001 → FINAL-001 | 完整回归、迁移和权限、监控与异步追踪、性能结果、三个故障案例、Compose 部署及恢复。真实模型与公网验收分别以授权和实测为准 |

真实试运行以 AI-002C 安全、账本和最低运行诊断通过为前置。ANO-001B 先用合成覆盖验证窗口契约，LOG-003 再接入采集覆盖，CF-001 不阻塞里程碑。[AI-002D](plans/AI-002-Real-LLM-Integration.md) 的 v3 已通过一次合成实测，质量评估待单独授权。
