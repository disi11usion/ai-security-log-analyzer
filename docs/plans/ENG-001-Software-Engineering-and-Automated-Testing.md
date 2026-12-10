# ENG-001 · 架构审查与核心测试

计划 2026-12-11，REV-002 评审后启动。关联 NFR-MAINT-01、NFR-TEST-01、NFR-ENG-01～04 与 AT-10。以包含 QA-001 的最新 `dev` 为基线，保留 Java 25、现有测试及 API、数据库和权限契约。

## 执行步骤

1. 记录 Git 分支和提交、JDK、Maven Wrapper、Bun、PostgreSQL/pgvector 版本。阅读 [AGENTS.md](../../AGENTS.md)、[SRS](../REQUIREMENTS.md)、[架构](../ARCHITECTURE.md)、[数据库](../DATABASE.md)、[进度](../PROGRESS.md)及相关 ADR。
2. 复用已有检查。从仓库根目录运行 `(cd backend && ./mvnw package)` 和 `(cd frontend && bun run build)`。按 [README](../../README.md) 在新建的本机 PostgreSQL/pgvector 测试库跑打包 JAR，核对实际连接目标，验证空库 Flyway 迁移，再执行 `python3 backend/scripts/check-demo.py --port <port>` 验证 SSH 合成导入、规则告警、去重及证据。检查有明确超时，只清理本次创建的测试资源。
3. 走读 `auth`、`demo`、`log`、`detection`、`knowledge`、`analysis`、`common` 和前端。记录模块依赖、事务/并发、权限、异常和可测性。优先核对 [采集事务](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)、[告警证据](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/AlertQueryService.java)、[检索与 RRF](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/)、[分析任务](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java)和[授权配置](../../backend/src/main/java/com/aisecurityloganalyzer/auth/security/AuthSecurityConfiguration.java)。区分可复现缺陷、源码事实和待验证风险。注明 Strategy、Adapter、Repository、任务状态机等实际代码位置，Transactional Outbox 属于 AI-003 规划。
4. 先对照已有 Java/Python 用例，再选最少验证。解析、规则、RRF 和 AI 输出按风险用 JUnit，Mockito 只用于隔离真实依赖。权限、发布状态、任务幂等/租约及迁移优先复用[隔离库脚本](../../backend/scripts/)。若触及权限或数据完整性，验证相关拒绝路径；若修改数据库迁移，验证空库与旧版升级。只有证据缺口或缺陷才补对应测试。Testcontainers 在现有隔离机制无法稳定复现时评估，ArchUnit 先验证兼容性与实际依赖。
5. 复核改动和可观察证据。保持变更限于测试、小范围可测性调整与文档。发现跨模块、API 或数据库契约变更须单独评审。生成简明模块图、风险清单、测试说明与中文学习笔记，更新 [PROGRESS](../PROGRESS.md)，等待负责人审查。

## 验收与交接

- 既有 Java 测试、前端构建和一条隔离库烟测有可复制命令与实际结果。关联检查未运行时标记 `NOT RUN`。
- 模块边界和优先风险有源码或复现依据；必要补测能在行为出错时失败。保留已有 Python 集成测试和 RAG 评估脚本。
- 向 ENG-002 交付复现命令、所需服务和候选架构约束。JaCoCo 报告与阻断阈值评审在 ENG-002；全量回归用于高风险改动及发布。
