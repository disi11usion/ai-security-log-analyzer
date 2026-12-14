# 数据访问规范 · REV-003

## 在哪里写代码

| 层 | 负责 | 本轮入口 |
|---|---|---|
| Controller | HTTP、参数、入口权限、DTO | DemoController、TextImportController |
| Application Service | 业务授权、事务边界、跨库表流程、任务状态机、解释行数 | DemoIngestionService、DetectionQueue |
| Repository | SQL 加载、参数绑定、执行、RowMapper、返回持久化记录及影响行数 | IngestBatchRepository、DetectionTaskRepository、DetectionRepository |
| Domain / Policy | 纯时间分类、规则和失败退避 | DetectionPolicy、DetectionRule |

服务经 Spring 代理开启事务，各 Repository 默认参与同一事务。禁止在拆分时偷偷加 REQUIRES_NEW、异步调用或改变隔离级别。本次保留 AnalysisRepository 既有独立短事务入口，供无外层事务的 Worker 调用。跨模块优先通过公开业务接口协调。

## 如何选 SQL

1. 简单主键、CRUD、少量固定条件可在 Repository 用 Java 文本块。优先 JdbcClient 命名参数，也允许沿用 JdbcTemplate。例见 [IngestBatchRepository.find](../../backend/src/main/java/com/aisecurityloganalyzer/demo/repository/IngestBatchRepository.java)。
2. 锁、租约、条件领取、CTE、多表关联、批量语义、ON CONFLICT、RETURNING OLD/NEW、向量、FTS、窗口和复杂统计优先放在 [resources/sql](../../backend/src/main/resources/sql)。哪怕只有数行，只要有并发契约、复用或独立分析执行计划的需要，就保留独立文件。简单单行参数更新复用 JDBC batch 可内联。现有 SQL 不批量搬家。
3. 若 Dashboard、搜索或报表动态组合大量增长，字段频繁变化且手工映射重复，再用一条真实查询评估 jOOQ 的编译期检查收益、生成流程、Java/Spring Boot/PostgreSQL 兼容性、许可和成本。本轮不引入代码生成或 ORM。

[SqlLoader](../../backend/src/main/java/com/aisecurityloganalyzer/common/SqlLoader.java) 通过 ConcurrentHashMap.computeIfAbsent 缓存非空 UTF-8 文本，固定前缀 classpath:sql/，文件为空或读取失败抛 IllegalStateException。路径仅由代码常量或内部固定名称选择，加载器本身不负责路径授权。本轮无需修改。

## 审查和验证

- 外部值一律绑定。动态列名、排序和方向从固定允许列表映射，不插入用户标识符。禁止记录原始日志、令牌、完整请求和模型响应。
- 关键 UPDATE 检查行数。领取为空可以空闲，授权未命中拒绝，租约写入零行按 LEASE_LOST 处理。存在校验不能替代写入条件。
- 按 [ADR-003](../adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md) 固定锁序。只读 GET 优先同一快照，写入时在锁内复核。now() 固定在事务开始，statement_timestamp() 适合单次选候选，等待后的实际有效期用 clock_timestamp() 再判。超时用事务级设置，失败后先回滚。
- Flyway 只追加。新约束须有合法和非法样例，升级保留既有快照。执行 python3 backend/scripts/check-core.py，DetectionChecks 在隔离库输出队首和规则窗口的 EXPLAIN ANALYZE 证据。对写入或锁查询只在可回滚隔离环境采样，记录行数、索引、计划与数据分布，小样本不能证明容量。
