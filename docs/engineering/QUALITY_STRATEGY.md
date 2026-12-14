# 工程质量策略

## 已核对的工程基线

首次工程检查基于 `dev` 的 `8ac939e`，两阶段修订复核基于 `dev` 的 `428cd0f` 和 `main` 的 `8c04948`。Java 25、Spring Boot 4.2.0、Spring AI 2.1.0、Maven Wrapper 3.9.11、JUnit Jupiter 6.1.3 和 Bun 锁文件已在仓库中。数据库为 PostgreSQL + pgvector，Flyway 当前迁移为 V001–V009。真实模型仍待授权，当前分析运行在本地 Mock。

| 范围 | 实际仓库 | 工程缺口 |
|---|---|---|
| Java 测试 | 7 个测试类，22 个 JUnit 测试，覆盖 SQL 资源、文档解析与分块、融合排序、Embedding 适配、分析上下文及输出验证 | 解析器、固定规则、任务状态和 HTTP 契约缺少对应 Java 测试。全后端 JUnit 基线行 26.62%、分支 31.11%，未统计 HTTP 集成测试 |
| PostgreSQL | 仓库有 9 个场景脚本和一个核心启动器用于 HTTP、实际 SQL 与隔离库验收。已有合成检索与分析评估脚本 | 启动器目前覆盖 demo 与 Mock 分析。仍缺 V008→V009 升级夹具 |
| 前端 | `bun run build` 同时做 TypeScript 检查和 Vite 构建。进度有历史 Chrome 验收记录 | 仓库未纳管前端单测、Playwright 脚本和浏览器测试入口。构建通过只说明静态类型和打包通过 |
| CI 与发布 | [ENG-002](../learning/eng-002-ci-baseline.md) 已配置构建、隔离库、依赖扫描和报告归档 | 远端运行与归档待验证。未启用覆盖率门禁、镜像构建与分支保护变更 |
| 运行诊断 | SLF4J 输出启动、登录失败、任务异常等运行事件。知识和导入接口已有局部 ProblemDetail 映射，前端统一基本 HTTP 错误 | 缺少统一错误码与请求关联、Actuator 端点、业务指标、OTel 日志与追踪。Spring AI 传递引入的 Micrometer 组件不能证明指标已经上报 |

## 架构审查初筛

| 模块 | 现状与优点 | ENG-001 验证点 |
|---|---|---|
| `auth` | Spring Security、JDBC Session、同源 CSRF 与逐请求权限版本检查 | 锁定匿名、权限不足、失效会话与写入 CSRF 的状态码和安全响应体 |
| `demo` / `log` | 解析和标准化后，由 `DemoIngestionService` 在同一事务写事件和更新告警。同源行锁及外部事件 ID 支撑幂等 | 显式记录无外部 ID 的文本重放语义。回归并发导入、事务回滚、深分页和错误映射。记录 `demo → detection.repository`、`demo → log.repository` 的现行编排依赖 |
| `detection` | 固定规则在 `DetectionRule`，告警证据和统计复用规则窗口，关键读取采用 PostgreSQL 可重复读 | 验证 UTC 半开区间、相同时间戳的稳定排序及统计和引用一致性。当前枚举集中规则策略，只有扩展证明需要时再拆接口 |
| `knowledge` | 分块策略、Embedding 端口与 Spring AI Adapter，JdbcClient Repository、活动空间、原子发布和只读快照 | 回归撤回/共享权限变化与发布、检索或上下文选取的交错。复用旧索引时验证发布资格。记录对认证仓储的现行依赖，避免新增跨模块写入 |
| `analysis` | 依赖注入、`AnalysisModel` 端口、本地 Mock 和结构化事实校验，持久任务有显式状态与租约 | 增加旧租约完成被拒绝、耗尽后终态、领取后权限撤销及格式失败测试。与索引任务的领取/终态协议先对照测试，再判断是否提取共享组件 |
| `common` | `SqlLoader` 通过 classpath 加载并缓存 SQL，已有空白、缺失和资源读取测试基础 | 保持基础工具无业务模块依赖。比较异常契约重复与业务差异，避免把所有逻辑收进 common |
| 前端 | 业务分包，`http-client.ts` 管理同源请求与 CSRF，React Query 管理轮询和缓存 | 验证注销/切换角色后的缓存隔离、任务轮询终态、失败反馈和不可信文本渲染 |

现有 code review 关注 SOLID 的职责、依赖方向及可替换性，识别 Strategy、Adapter、Repository、Dependency Injection、Ports and Adapters 和数据库任务状态机。当前没有独立 Transactional Outbox。固定规则是同步事务，AI-003 的持久分析意图仍是规划。两个 500 ms 的调度入口可能争用执行资源，高峰排队、慢调用影响、事务持锁范围和错误响应差异均列为待验证点。

## 测试与门禁的演进

1. **最小验证（ENG-001）。** 复用现有 JUnit、Bun 构建和一条 PostgreSQL 合成日志烟测，记录能重跑的命令。后续按改动选关键断言，权限、脱敏、迁移、事务及幂等变更优先验证负向场景。Python 和 RAG 评估继续保留。MockMvc、Mockito、Testcontainers、ArchUnit 和 Playwright 有实际收益时再引入。
2. **报告模式（ENG-002 早期）。** GitHub Actions PR 和 `dev/main` 推送运行可复现的 Maven 构建、Java 测试、TypeScript 检查、Bun 构建及隔离库迁移。先归档可用的 Surefire JUnit XML 和脱敏集成结果。JaCoCo 兼容性验证与行、分支覆盖率基线放在报告阶段，首轮 CI 优先构建与已有测试。记录实际模块依赖的最小检查，以及可用的依赖漏洞检查及结果；工具不兼容时记录缺口。规划按对象逐步试用 Checkstyle、SpotBugs、ArchUnit、CodeQL 或 Trivy，确认仓库资格、输入范围、运行时间和误报再升级门禁。[PostgreSQL 服务容器](https://docs.github.com/en/actions/tutorials/use-containerized-services/create-postgresql-service-containers)
3. **阻断模式（经批准）。** 稳定构建、测试、空库和旧库迁移作为必需检查。模块边界只允许有书面依据与到期日的例外，已知严重安全缺陷须处理或获人工签批、限定范围及期限。新增代码行覆盖率 ≥80%、分支 ≥70% 为初始建议，基线评审后才开启。SRS 的核心模块覆盖目标继续单列。报告分母、包含/排除规则、比较基准、无新增可执行行/分支的 N/A 规则。PIT 变异测试留作夜间候选。
4. **打包与部署（ENG-002、DEP-001）。** 镜像构建先验证并扫描，不发布。固定 JDK/Bun、锁文件和镜像来源与摘要。分离 PR 构建权限与受保护发布环境，默认只读 Token，禁止不可信 PR 使用部署/模型秘密；固定 Actions 提交 SHA。稳定的 required check 名称覆盖文档 PR，避免路径过滤造成检查一直等待。配置分支规则、镜像发布、部署及回滚由负责人单独批准。[必需检查说明](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks)

## 运行质量证据

第一阶段保留脱敏关联、健康和可诊断错误，供 CORE-001 与 AI-002C 验收。OBS-001 完善日志及低基数指标，OBS-002 验证异步 Trace 和告警。PERF-001 测基线，PERF-002 在隔离环境复现并验证故障修复。工程成功率指技术调用或任务完成比例，结构化输出及引用通过率指已验证的契约，真实 AI 准确率须另有标签和评审。三者分开报告。安全日志是输入数据，应用运行日志仅记录处理过程。

[两阶段计划](../plans/REV-002-December-Two-Stage-Sprint.md)区分 12 月 22 日核心冻结与 12 月 29 日最终发布验证。每项任务提交可重跑的命令、具体测试环境、结果、已知风险、未执行项及适用的性能/可观测性变化。质量门禁通过后仍需人工审批。参见 [AI 协作流程](AI_DEVELOPMENT_WORKFLOW.md) 和 [ENG-001 实施指令](../plans/ENG-001-Software-Engineering-and-Automated-Testing.md)。

## REV-003 · 可靠性与浏览器复测

常规离线回归在仓库根运行。要求原生 PostgreSQL 19 + pgvector 和已有构建依赖。check-core 使用临时集群，不传入开发库连接。

```sh
python3 backend/scripts/check-toolchain.py
(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)
python3 backend/scripts/check-core.py
(cd frontend && bun test && bun run build)
git diff --check
```

除原 9 套外，check-core 运行 ReliabilityChecks 和 AnalysisLeaseChecks。断言基于持锁确认、独立连接、数据库状态、受影响行数和提交结果。等待上限用于终止挂起，不能只凭 sleep 断言并发。保留 Cloudflare 本地合同、账本竞争与离线回放。隔离库摘要见 backend/target/core.txt，禁止上传原始日志和凭据。

可选 macOS 浏览器检查使用本机 Chrome、Node 和独立安装在忽略目录的 playwright-core，不改前端依赖或构建方式。先完成上述构建，以下首行仅用于准备测试工具。

```sh
npm install --prefix backend/target/rev-browser --ignore-scripts --no-audit --no-fund playwright-core@1.66.0
python3 backend/scripts/check-browser.py
```

[启动器](../../backend/scripts/check-browser.py)创建临时集群、随机合成账号，启动真实 Spring Boot 和 Vite preview。[场景](../../backend/scripts/rev003-browser.cjs)在 1440×920 和 390×844 登录，验证 SSH 排队、连续三次 GET 503、手动恢复、仅一次 POST、成功刷新告警。通过临时库触发器使 Nginx 任务失败，恢复后 ADMIN 重试并核验审计。离开页面后检查读取停止，退出并切换分析员，原批次不可见。故障只注入指定 GET 及临时库，成功路径请求真实后端。移动视口模拟不覆盖实体 iOS/Safari。浏览器专项本地执行，未配置为 CI 门禁。

## AI-003 · 自动编排回归

在 REV-003 的复测命令中，check-core.py 增加第 10 套 [automation](../../backend/scripts/check-automation.py)。使用独立集群和真实 HTTP 会话。通过两个并发会话、固定合成时间、在临时库调整冷却截止和故障触发器，验证请求重放、授权、版本冲突、告警关联、限额及调度失败后的原子性。DetectionChecks 验证末次写入失败后无孤立意图。AnalysisLeaseChecks 验证两个连接不能同时占用分析槽，策略在准入后关闭会阻止结果提交。check-mock-analysis.py 同时验证自动 RAG 的共享权限、知识撤回以及 Chat 替身被自动路径拒绝。

check-browser.py 新增两种视口的管理员启停、自动结果、人工重分析及分析员权限检查。测试用独立来源名区分两种视口，不传递真实日志或供应商凭据。
