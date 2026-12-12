# ENG-001 · 从合成导入到分析租约

2026-12-12，基线 `dev@e54df6d`。按[实施计划](../plans/ENG-001-Software-Engineering-and-Automated-Testing.md)自审，关联 NFR-MAINT-01、NFR-TEST-01、NFR-ENG-01～04，提供 AT-10 的部分本地证据。保持 API、表结构、权限与 UI-001 不变。独立评审和负责人验收待办。

## 模块图与源码走读

下图箭头表示调用或依赖，省略同模块内部调用。[Java 源码根目录](../../backend/src/main/java/com/aisecurityloganalyzer/)下按功能定位。

```text
React → HTTP → auth 过滤器 → 对应控制器
demo → log、detection → log
analysis → auth、detection、knowledge
knowledge → auth
各业务模块 → common
```

1. **权限与界面。** `auth/security/AuthSecurityConfiguration` 在白名单之外默认拒绝。ADMIN 和 ANALYST 都可提交手动分析。新版 [AlertAnalysis](../../frontend/src/features/analysis/AlertAnalysis.tsx) 按告警 ID 缓存，活动任务每秒轮询，能展示 LEASE_EXHAUSTED。[文档抽屉](../../frontend/src/features/knowledge/KnowledgeWorkspace.tsx) 用文档 ID 重建详情组件。前端隐藏操作只改善体验，服务端仍需逐请求授权。
2. **写入与检测。** `demo/application/DemoIngestionService` 在同一事务锁定来源、写入事件，按集合去重窗口后更新告警。Repository 隔离 SQL，`DetectionRule` 枚举承担规则策略选择。优点是整批回滚简单，代价是同来源并发写需要等待。LOG-003A 再处理无 ID 批次重放和异步检测。
3. **查询一致性。** `log/api/LogController` 限制每页 1–200 条，多取一行计算 hasNext，按事件时间和 ID 倒序。`detection/application/AlertQueryService` 使用可重复读保证单次详情查询内告警与证据一致。两次翻页之间仍可能有新事件写入。
4. **知识与模型。** `knowledge/application/VectorRetrievalService` 检查检索用途、可见性与参数，`RankFusion` 按各路名次累加 1/(k+rank)，缺席计零，再限制来源和重叠。这样无需校准两路分值，但会损失绝对分差。`SpringAiEmbeddingAdapter` 负责适配，分析通过 KnowledgeRetrieval 和 AnalysisModel 接口隔离依赖。当前仅本地 Mock。
5. **租约状态机。** [AnalysisWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java) 领取后检查账号，成功前再次检查。[任务 SQL](../../backend/src/main/resources/sql/analysis/) 使用 SKIP LOCKED 认领，每次生成新令牌并计次。终态更新要求 RUNNING、令牌相同且租约有效。仅检查时间会让旧工作器借用新租期，仅检查令牌则无法挡住过期后尚未重领的写入。

## 风险和验收边界

- **源码确认，优先跟进 F1。** 分析租期 60 秒，无续约。[AnalysisRepository.complete](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/repository/AnalysisRepository.java) 丢弃更新行数。数据库拒绝旧结果已实测，Java 层未记录该事件。慢调用可能重复执行，尚未模拟真实长调用。接入付费模型前需评审超时、续约、重复计费和零行写入诊断，日志避免记录内容及租约令牌。
- **候选 CI 约束。** 按现有 import，common 无业务依赖，log 和 detection 不依赖 analysis。保留 `common/SqlLoader` 的资源缓存和缺失、空白异常测试。ENG-002 先报告依赖方向和覆盖率。Transactional Outbox 留在 AI-003 规划。
- **UI 待验证。** [告警详情](../../frontend/src/features/alerts/AlertWorkspace.tsx) 依赖当前列表找到选中项。列表刷新挤出该项时可能出现空抽屉，需浏览器复现。Vite 主包 763.61 kB，尚无加载耗时测量。

## 复验与结果

从仓库根目录运行。实测 macOS、JDK 25.0.2、Maven Wrapper 3.9.11、Bun 1.4.5、PostgreSQL 19.0、pgvector 1.0.0。前端需已按锁文件安装依赖。

```sh
(cd backend && ./mvnw package)
(cd frontend && bun run build)
```

22 个 JUnit 测试通过，无跳过。TypeScript 与 Vite 通过，存在上述体积警告。

数据库复验使用两个新建的本机隔离空库，分别运行一次以下步骤。实测使用临时原生集群、回环地址、随机端口、合成管理员及独立工作目录，结束后临时集群已停止并清理。复验时先按 [README](../../README.md) 注入合成凭据，两个终端共用 PGHOST=127.0.0.1、PGPORT、PGUSER、PGDATABASE、AUTH_TEST_USERNAME 和 AUTH_TEST_PASSWORD。用本地密码文件供 psql 登录，DATABASE_PASSWORD 由环境注入。Mock 库名须匹配 auth_test_ai001_[a-z0-9_]+。

```sh
# 终端一，从仓库根目录启动，使用不含 .env 的工作目录
export SERVER_ADDRESS=127.0.0.1 SERVER_PORT=18080 DATABASE_USERNAME="${PGUSER:?}"
export DATABASE_URL="jdbc:postgresql://127.0.0.1:${PGPORT:?}/${PGDATABASE:?}"
export AUTH_BOOTSTRAP_USERNAME="${AUTH_TEST_USERNAME:?}" AUTH_BOOTSTRAP_PASSWORD="${AUTH_TEST_PASSWORD:?}"
jar="$PWD/backend/target/ai-security-log-analyzer-0.1.0-SNAPSHOT.jar"
(cd "$(mktemp -d)" && java -jar "$jar")
```

```sh
# 终端二，确认 JDBC 会话所在库、迁移和扩展后，每个空库只运行对应脚本
psql -X -c "SELECT current_database(), inet_server_port(), datname FROM pg_stat_activity WHERE application_name LIKE '%JDBC%';"
psql -X -c "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank; SELECT extversion FROM pg_extension WHERE extname='vector';"
# 第一库
python3 backend/scripts/check-demo.py --port 18080
# 停止第一库后端，切换到第二库并重新启动、核对连接后执行
python3 backend/scripts/check-mock-analysis.py --port 18080 --database "$PGDATABASE"
```

- 两库均核对 JDBC 目标，Flyway V001–V009 全部成功。SSH 阈值、去重、证据、窗口与来源边界、非法输入回滚及并发批次通过。
- [Mock 集成脚本](../../backend/scripts/check-mock-analysis.py) 通过并发幂等、CSRF、权限、知识撤回和引用检查。新增用例在未提交事务内复用生产 complete.sql，避免后台线程抢走夹具。过期同令牌、有效期内旧令牌、当前有效令牌分别写入 0、0、1 行。最后一项防止 SQL 永远拒绝也误通过。回滚后另用真实调度器验证第二次领取成功、证据不变，第三次过期进入 FAILED / LEASE_EXHAUSTED 并清空租约、无结果。
- NOT RUN：多工作器真实超时竞争、领取后中途撤权、浏览器联调、全量 Python 与 RAG 评估、升级迁移、CI、覆盖率、性能及恢复演练。未使用真实模型。

## 独立练习与面试

练习：用同样的回滚夹具验证成功写回后再次完成同一任务影响零行，检查首次终态保持不变。

1. 为什么 SKIP LOCKED 仍需要租约令牌？
2. 为什么要用正向写入作为对照？
3. 如何区分模型调用成功、结果成功落库和实际计费？
4. 为什么可重复读无法保证跨请求分页的一致性？

建议提交 `test(analysis): verify lease fencing and retry exhaustion`。
