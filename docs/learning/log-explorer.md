# 学习笔记 · LOG-001 日志列表与查询

这个切片让本地合成事件可以直接查询。先在告警工作台导入示例，再打开“日志查询”，按来源、IP、事件类型或 UTC 时间范围筛选，点击“详情”比较事件时间和接收时间。

## 1. 动态 SQL 怎样组合

[LogController](../../backend/src/main/java/com/aisecurityloganalyzer/log/api/LogController.java) 校验 HTTP 参数和时间范围，再将筛选条件交给 [LogRepository](../../backend/src/main/java/com/aisecurityloganalyzer/log/repository/LogRepository.java)。基础查询和条件片段各自保存在 [SQL 资源目录](../../backend/src/main/resources/sql/log/)。

以填写了来源和 IP 为例，Repository 加入预先写好的 `AND s.source_key = :sourceKey` 和 `AND e.source_ip = CAST(:sourceIp AS inet)`，同时把用户值放进 JdbcClient 的参数表。没有填写的条件不进入 SQL。可以变化的是选中的固定片段和参数值，语句结构由仓库代码和资源定义。时间范围使用 `[from, to)`，上一段的结束时间可以直接作为下一段的开始时间。

## 2. 为什么排序要有两个字段

列表使用 `ORDER BY event_time DESC, id DESC`。日志批次内可能有多条相同时间的事件。如果只按时间排序，数据库对同时间行的相对顺序没有保证，翻页时可能看到重复或遗漏。

API 从第 0 页开始，每页默认 50 条、最多 200 条。数据库读取 `size + 1` 条，最后一条只用来计算 `hasNext`。这样前端就知道何时禁用“下一页”，无需每次查询先统计全部记录。此实现使用 OFFSET，适合本地演示和逐页操作。深页会增加扫描代价，两次翻页请求之间写入新日志也可能让行跨页移动。数据量或写入频率上升时，可用事件时间和 ID 一起做游标。

## 3. 怎样看执行计划

原有复合索引以来源、类型、IP 开头。四项组合筛选能利用这些前导列。默认日志列表没有这些等值条件，因此 PostgreSQL 在索引增加前读取全表，并为 `LIMIT 51` 做 Top-N 排序。[PostgreSQL 多列索引](https://www.postgresql.org/docs/current/indexes-multicolumn.html)

在本机隔离库创建 60,000 条合成事件、32 个来源，执行 `ANALYZE` 后，以相同数据对比增加 V003 前后的 `EXPLAIN (ANALYZE, BUFFERS)`。可以用下面的简化查询学习怎么看执行计划。按服务实际查询复现时，再加入来源表连接、可选条件以及 OFFSET。

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, event_time
FROM security_event
ORDER BY event_time DESC, id DESC
LIMIT 51;
```

[V003](../../backend/src/main/resources/db/migration/V003__index_events_for_log_explorer.sql) 新增与排序一致的 B-tree。默认首页的实际计划改为索引扫描，拿到 51 条即可停止。索引会额外占用磁盘，写入事件时也需要更新，因此本轮增加一个有执行计划依据的索引。以样本上的节点选择和读取行数作为判断依据，执行时间只代表本次环境。[PostgreSQL 索引与排序](https://www.postgresql.org/docs/current/indexes-ordering.html) · [数据库设计与实测结果](../DATABASE.md)

## 4. API 设计和前端分工

| 接口 | 用途 |
|---|---|
| `GET /api/v1/demo/logs` | 返回按条件筛选及分页后的 `items`、`page`、`size`、`hasNext` |
| `GET /api/v1/demo/logs/{id}` | 使用日志 UUID 查详情，合法但不存在的 UUID 返回 404 |
| `GET /api/v1/demo/log-sources` | 返回来源列表作为筛选项。它独立于当前页，所以来源下拉框可以显示日志本页以外的来源 |

列表和详情只映射当前保存的事件字段。事件时间用于排序和筛选，接收时间用于判断数据何时写入。查询参数格式错误返回 400。React 通过 [LogExplorer](../../frontend/src/features/logs/LogExplorer.tsx) 将已应用的筛选、页码和页大小写入 TanStack Query 的缓存键。TanStack Table 渲染服务器返回的那一页，因此页面切换会触发请求，筛选变化回到第一页。对应需求是 FR-LOG-06 的本地演示子集。[需求规格](../REQUIREMENTS.md)

## 验证与复习

在一份空的 test 数据库启动打包 JAR 后，从项目根目录执行 `python3 backend/scripts/check-log-explorer.py`。脚本会写入合成数据，验证四项组合筛选、时间边界、跨页排序、非法输入、来源列表和详情。[日志查询回归脚本](../../backend/scripts/check-log-explorer.py)

1. 构造两条时间相同的事件。只有时间排序时，哪一步保证了或没有保证它们的先后顺序？
2. 每页 50 条且查询返回 51 条时，为什么接口只给客户端 50 条？
3. 用同一数据分别对默认列表和来源、类型、IP、时间的组合查询执行 `EXPLAIN (ANALYZE, BUFFERS)`。观察两条查询用的索引和是否还需要 Sort。
4. 想象你已打开第二页，这时另一个进程插入新日志。OFFSET 和游标分页各会怎样处理？
