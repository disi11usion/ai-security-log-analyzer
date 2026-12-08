# 学习笔记 · SSH Demo 的 Repository 与 SQL 资源

## 从一次导入读代码

| 层 | 要看什么 |
|---|---|
| Controller | JSON 与文本请求分别完成输入校验，然后交给同一个导入用例 |
| Service / DetectionRule | 管理事务边界，由内置规则定义窗口、事件条件和告警阈值 |
| Repository | 使用 JdbcClient 绑定参数、执行 SQL、将结果映射为 Java 记录 |
| SQL 文件 | 定义 PostgreSQL 如何加锁、去重、按时间窗统计和查询证据 |

先读 [DemoIngestionService](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)，再顺着调用打开 [LogSourceRepository](../../backend/src/main/java/com/aisecurityloganalyzer/demo/repository/LogSourceRepository.java)、[SecurityEventRepository](../../backend/src/main/java/com/aisecurityloganalyzer/log/repository/SecurityEventRepository.java) 和 [DetectionRepository](../../backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)。每个 Repository 的构造器列出了它用到的 SQL 资源。

## 1. 为什么 SQL 离开 Java 后仍需要绑定参数

SQL 写在文件中只改变文件组织。把日志中的 IP 或来源直接拼进 SQL，仍会混淆数据和语句。现在每个文件保留 `:sourceId`、`:sourceIp` 等占位符，Repository 通过 JdbcClient 的 `.param(...)` 提交值。JdbcClient 底层使用 JDBC 预编译语句处理参数。表名、操作和排序规则由受版本控制的 SQL 文件写明。[JdbcClient API](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/jdbc/core/simple/JdbcClient.html)

例如 [事件入库 SQL](../../backend/src/main/resources/sql/event/insert-event.sql) 使用 `ON CONFLICT DO NOTHING`。有外部事件 ID 的记录发生冲突时，`RETURNING` 不返回行，服务将它计入重复数。成功写入时，`RETURNING` 给出 PostgreSQL 归一化后的源 IP 和存储时的事件时间。规则据此计算窗口。成功登录仍会保存，但不匹配 SSH 失败规则。

## 2. 为什么事务留在 Service

- 写入先登记来源，再用 [FOR UPDATE](../../backend/src/main/resources/sql/source/lock-by-key.sql) 锁定该来源行。事件写入和告警更新处于同一事务，锁一直持有到事务结束。同一来源的并发批次因此按序完成。一个批次中途出错时，已写的事件也随事务回滚。
- 告警详情先读取告警，再查询其证据。这两次读取共享 `REPEATABLE_READ` 快照。即使另一事务在两次查询之间追加了证据，当前请求仍会看到同一版本的告警计数和证据。实测中并发提交将 5 条变为 6 条，进行中的请求看到 5/5，下一次请求看到 6/6。
- 固定窗口仍按 `[窗口起点, 窗口终点)` 筛选。同一来源、IP、规则和窗口由 [告警冲突更新 SQL](../../backend/src/main/resources/sql/alert/threshold-and-conflict.sql) 去重并更新计数。

## 3. 为什么打包后使用 classpath 流

IDE 中可以从磁盘看到 SQL，Spring Boot 打包后会把它放到 JAR 的 `BOOT-INF/classes/sql/`。JAR 中的条目可通过 classpath 输入流读取。把条目当普通文件路径打开会依赖运行方式和目录结构。[Spring 资源读取](https://docs.spring.io/spring-framework/reference/core/resources.html)

[SqlLoader](../../backend/src/main/java/com/aisecurityloganalyzer/common/SqlLoader.java) 按资源路径缓存 UTF-8 SQL 文本。各 Repository 创建时加载所需语句，缺失或空文件会在启动阶段报出具体路径。SQL 文本被缓存，查询结果每次都从数据库读取。

## 验证和复习

- 在 `backend/` 运行 `./mvnw package`，包含 [SqlLoaderTest](../../backend/src/test/java/com/aisecurityloganalyzer/common/SqlLoaderTest.java) 的四项测试。覆盖真实 classpath、JAR 内 UTF-8 文本和缓存、缺失文件、空文件。
- 用空的隔离数据库启动打包 JAR。在项目根目录运行 [JSON 回归](../../backend/scripts/check-demo.py) 和 [SSH 文本回归](../../backend/scripts/check-ssh-text.py)，为两组数据分别准备空库。测试覆盖原响应字段、回滚、同源并发、窗口边界，以及无外部事件 ID 的证据。
- 需求关联为 FR-LOG-05（重复统计）、FR-DET-02/03/04（窗口、证据和重复运行）。[需求规格](../REQUIREMENTS.md)

复习练习：

1. 从导入入口追到 `ON CONFLICT`。解释重复事件为什么不会触发重新计数。
2. 如果只给 Repository 的加锁方法开一个短事务，为什么锁保护不了后面的告警统计？
3. 对比告警详情的两次查询。若隔离级别改为 `READ_COMMITTED`，并发写入可能出现哪两种版本的数据？
