# ENG-001 · 架构审查与自动化测试实施指令

**状态** TODO，REV-002 经负责人审查后启动。**关联** NFR-MAINT-01、NFR-TEST-01、NFR-ENG-01～04、AT-01～03、AT-05～08、AT-10。以同时包含 QA-001、Java 25 及最新依赖升级的当前 dev 为基线。

## 1. 任务边界和前置检查

1. 执行 `git status --short --branch`、`git log -1 --oneline` 和 `git rev-parse HEAD`，记录提交、JDK、Maven Wrapper、Bun、PostgreSQL、pgvector、OS/架构和测试浏览器版本。读取 [AGENTS.md](../../AGENTS.md)、[SRS](../REQUIREMENTS.md)、[架构](../ARCHITECTURE.md)、[数据库](../DATABASE.md)、[进度](../PROGRESS.md)、ADR-002～010 及 [工程质量策略](../engineering/QUALITY_STRATEGY.md)。
2. 记录 [POM](../../backend/pom.xml)、[前端脚本](../../frontend/package.json)、[Java 测试目录](../../backend/src/test/)和 [Python 集成目录](../../backend/scripts/) 的实际入口。避免清理用户未提交内容。先复现首轮烟测所需的已有用例。
3. 工作只覆盖基线测量、架构审查、必要测试、可重复的测试入口和测试所需的小范围可测性调整。API、数据结构、权限、业务阈值及任务行为视为契约。发现真实缺陷，先写可失败的最小用例，再按影响决定在任务内修复或独立交付。跨模块大重构、任何迁移或业务契约变化先请负责人评审。
4. 默认 Java 25、Spring Boot 4.2、Bun 和本机原生测试库。测试不使用日常开发库或真实服务。CI 工作流和门禁、正式部署、可观测性平台及真实 Embedding/LLM 分别由后续任务实施。

## 2. 复现与测量

首轮复用现有工具和脚本：

1. 从仓库根目录执行 `(cd backend && ./mvnw package)` 和 `(cd frontend && bun run build)`。两条命令分别覆盖现有 Java 测试和前端类型检查/打包。
2. 用打包 JAR 连接一个新的本机 PostgreSQL + pgvector 隔离库，验证空库启动迁移，再运行 `python3 backend/scripts/check-demo.py --port <port>`，核对合成 SSH 日志导入、告警证据和去重。执行前按 README 注入测试账号，并校验回环地址、独立库名及实际连接目标。等待后端就绪设上限，只清理本次创建的资源。
3. 将启动、测试库配置和运行命令写成从干净 checkout 可照做的短说明。重复启动和数据准备开始影响进度时，再把命令固化成统一脚本。

首轮记录命令、范围和结果即可。测覆盖率和引入 JaCoCo 放到 ENG-002 的报告阶段，覆盖率达标不作为 ENG-001 或普通功能起步的条件。需要度量时分别报告行、分支和用例范围，明确合并后的分母。

## 3. 架构审查

按 `auth`、`demo`、`log`、`detection`、`knowledge`、`analysis`、`common` 和前端边界记录代码位置、依赖方向、公开接口、异常、事务、状态和可测性。用 SOLID 和可替换测试定位设计收益。给每个发现标记已复现缺陷、源码可证现状、风险假设或设计债务，附严重程度、修复范围和验证依据。

至少检查以下位置：

- [DemoIngestionService](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 的同源锁、幂等与告警事务，以及已有输入限制。
- [AlertQueryService](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/AlertQueryService.java) 的证据分页和可重复读，检查规则、计数与证据是否使用相同窗口语义。
- [AnalysisWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java) 和 [VectorIndexWorker](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorIndexWorker.java) 的错误分类、租约所有权、轮询等待和进程退出后的恢复。
- [AuthSecurityConfiguration](../../backend/src/main/java/com/aisecurityloganalyzer/auth/security/AuthSecurityConfiguration.java)、错误映射及 [前端 HTTP 客户端](../../frontend/src/shared/api/http-client.ts) 的状态码、权限与脱敏一致性。

逐项确认 Strategy、Adapter、Repository、Dependency Injection、端口和适配器、任务状态机实际位置，说明 Transactional Outbox 目前属于 AI-003 规划。用源码依赖表作为 ArchUnit 初始规则依据。优先试 `common` 无业务依赖和禁止新增跨模块仓储写入，现行依赖可登记为明确例外。未来模块图不用作当前测试的假想规则。

## 4. 按改动选择后续测试

| 改动范围 | 优先验证 |
|---|---|
| 规则、解析或输出结构 | 先复用最贴近的单测或脚本。新增行为或风险缺口时，补一条最能定位问题的断言，包含易错边界或反例 |
| 登录、权限、CSRF、脱敏、AI 出站 | 使用已有隔离集成脚本或补小幅负向用例，验证匿名、无权或数据不合规时被拒绝 |
| 持久化、迁移、并发和任务状态 | 用真实 PostgreSQL + pgvector 验证受影响路径。迁移变更验证空库和从受影响旧版升到当前版本，事务或租约变更验证回滚、重放或恢复 |
| 普通前端改动 | 类型检查和构建，交互变更检查受影响页面。Playwright 在端到端流程频繁回归或需要 CI 时单独引入 |
| RAG 策略 | 保留已有标注和评估脚本。只有检索或生成行为变化时再重跑对应评估 |

完整 Python 回归适用于发版或跨模块高风险修改。MockMvc、Mockito、Testcontainers、ArchUnit 和 Playwright 皆为按需候选。首轮以源码审查记录边界和例外。

## 5. 执行、审查和验收

- **AC-ENG-001-01** 写出可审查的模块依赖图和风险清单，区分当前和规划架构。每项优先修复包含复现或单测证据。
- **AC-ENG-001-02** 记录现有 Java 测试、前端构建和一条隔离库烟测的结果、环境与复现方式。未运行的检查标为 NOT RUN。
- **AC-ENG-001-03** 验证改动涉及的关键契约。发现实际缺陷时先确保有最小可复现证据。新增测试以能证明该风险为限。
- **AC-ENG-001-04** 记录供 ENG-002 复用的命令和运行前提。覆盖率工具、浏览器自动化和统一脚本按收益分期评估。
- **AC-ENG-001-05** 更新 PROGRESS、测试说明和中文学习笔记。说明模块测试如何独立编写、如何反证 AI 生成代码、如何诊断并发和性能、如何在面试中介绍取舍。按治理要求记录负责人评审。

若发生测试失败，保留首次失败和原因，用最小变更复跑相关测试，再按影响范围扩大回归。交付包括需求映射、代码路径、接口、权限、性能与可观测性评估、实际命令、报告和限制。尚未配置的 CI、追踪或扫描不计入验收。等待负责人决定提交、推送和门禁启用。
