# 数据库设计

当前本地演示通过 [V001](../backend/src/main/resources/db/migration/V001__local_log_demo.sql) 创建三张业务表，通过 [V002](../backend/src/main/resources/db/migration/V002__enable_pgvector.sql) 启用 `vector` 扩展。先用 Flyway 支持实际交付的功能，后续按功能增加迁移。[INIT-005 原始设计及 SQL](archive/init-005/DATABASE.md) 保留为参考。

| 表 | 用途 |
|---|---|
| `log_source` | 来源键唯一。首次导入时登记来源 |
| `security_event` | 记录事件时间、接收时间、事件类型、源 IP 和可选外部事件 ID。同一来源下外部事件 ID 唯一 |
| `security_alert` | 同一规则、来源、源 IP 和窗口起点唯一，保存当前窗口命中数 |

小批量导入和规则计数在同一事务执行。导入以来源行锁串行化同源请求，两个同时到达的小批次不会各自错过阈值。UTC 窗口按实际入库的事件时间计算。证据与计数使用相同规则谓词，分页参数默认为 100 条、最多 200 条。告警列表仍返回最近 100 条。无外部事件 ID 的重复输入分别计数。

初版用确定性 SSH 规则接收合成 JSON。更多解析器、告警调查及留存会随功能逐步补齐。向量字段和索引随知识库功能引入。若实验库曾应用原始草案 SQL，使用独立空库验证当前迁移。


## 日志查询索引

[V003](../backend/src/main/resources/db/migration/V003__index_events_for_log_explorer.sql) 为日志列表增加 `(event_time DESC, id DESC)` 索引。原有检测索引 `(source_id, event_type, source_ip, event_time, id)` 保留给窄范围组合查询。使用本机 PostgreSQL 19.0、32 个来源和 60,000 条合成事件，在相同数据上执行 `EXPLAIN (ANALYZE, BUFFERS)`。默认页为 `LIMIT 51 OFFSET 0`，包含一条用来判断 `hasNext` 的记录。

| 查询路径 | V003 前 | V003 后 |
|---|---|---|
| 默认首页 | 全表扫描 60,000 条，Top-N 排序，19.298 ms | 时间与 ID 索引读取 51 条，无 Sort，0.059 ms |
| 仅时间范围 | 全表扫描后保留 54,000 条，Top-N 排序，16.138 ms | 时间与 ID 索引读取 51 条，无 Sort，0.069 ms |
| 来源 + IP + 类型 + 时间 | 检测索引定位 13 条，再排序，0.071 ms | 仍使用检测索引，0.071 ms |
| 仅来源首页 | 来源前缀索引定位后做 Top-N 排序，1.132 ms | 时间索引顺序扫描并按来源过滤，0.329 ms |

以上为本次样本结果。深页和高度偏斜的来源分布会产生不同执行计划。


## 用户、角色与 JDBC 会话

[V004](../backend/src/main/resources/db/migration/V004__user_accounts_and_sessions.sql) 追加身份及会话表。Spring Session 的建表初始化关闭，由 Flyway 管理同一套结构。

| 表 | 关键约束及用途 |
|---|---|
| `app_user` | UUID 主键、唯一用户名、BCrypt 哈希、启用状态和权限版本 |
| `app_role` | 初始化 ADMIN 和 ANALYST 两种角色，角色代码唯一 |
| `app_user_role` | 用户与角色外键，复合主键防重复授权 |
| `spring_session` | 会话 ID 唯一，过期时间和主体名称各有索引，便于清理和查询 |
| `spring_session_attributes` | 按会话主键和属性名存储 Spring Security 上下文、CSRF Token 等属性。删除会话级联删除属性 |

角色关系变更、账号启用状态变化或哈希变化时，同一数据库事务内递增 `auth_version`。认证后的每次请求按用户主键检查启用状态和版本。会话保留的是登录时的版本，旧版本在下一次请求时销毁。初始化管理员在同一事务中新增用户并授予 ADMIN，唯一用户名约束用于保证重复初始化不会改写已有账号。原有日志表和索引保持原契约。


## HTTP 事件与规则查询

[V005](../backend/src/main/resources/db/migration/V005__http_event_attributes.sql) 在 `security_event` 追加 `http_method`、`request_path` 和 `http_status`。CHECK 约束要求 HTTP_REQUEST 三列完整且状态码在 100–599，其他事件使用 NULL。SSH 历史数据与外部事件 ID 约束沿用原结构。一个 HTTP 事件只占用一行，证据由规则窗口动态关联。

告警计数与证据查询先按 `(source_id, event_type, source_ip)` 缩小范围，再按 `event_time` 找到 UTC 半开窗口的记录。4xx 查询额外过滤状态码 400–499。分页使用 `ORDER BY event_time, id`，与既有检测索引顺序一致。

以本机 PostgreSQL 19.0、12 个来源和 60,000 条合成 HTTP 事件执行 `EXPLAIN (ANALYZE, BUFFERS)`：

| 查询 | 扫描方式 | 本次执行时间 |
|---|---|---:|
| HTTP 请求频率计数 | `security_event_rule_lookup_idx` 的 Index Only Scan，240 行 | 0.039 ms |
| HTTP 4xx 证据首页 | 同一索引顺序扫描并过滤状态，返回 100 行，过滤 298 行，无 Sort | 0.198 ms |
| Log Explorer 方法 + 状态 + 路径首页 | `security_event_time_id_idx` 倒序扫描，返回 51 行，过滤 2,071 行，无 Sort | 0.341 ms |

样本计划支持沿用现有索引。更深的 OFFSET、分布偏斜或更大的数据量需要重新测量。


## 知识文档、版本和分块

[V006](../backend/src/main/resources/db/migration/V006__knowledge_documents_and_chunks.sql) 新增以下三表。UUID 用于对外标识，原有 V001–V005 继续应用。

| 表 | 关系与约束 |
|---|---|
| `knowledge_document` | 文档标题、来源、许可、可见性及生命周期。外键指向创建账号。常规列表和共享有效列表各有稳定排序索引 |
| `knowledge_version` | 文档的一对多历史版本。每个文档内版本号、SHA-256 唯一，保存规范化文本、类型及分块数。数据库生成码点数量 |
| `knowledge_chunk` | 版本的一对多稳定分块，`(version_id, chunk_index)` 唯一，保存标题路径、策略、策略版本和原文定位。约束验证块长度与区间长度一致 |

定位单位为规范化原文的 Unicode 码点，从 0 开始，`[source_start, source_end)` 包含起点、排除终点。所有块文本均可由指定版本按区间重建。规范化只处理 BOM 和换行，不折叠空白、列表或代码片段。

创建、上传新版本和生命周期变更使用同一文档事务边界。新版本及状态变更按文档行锁串行化。新版本、撤回和删除递增 `publication_revision`。未来 `knowledge_index` 可以绑定文档、版本和该修订，独立维护构建和发布状态；`embedding_space` 隔离模型和维度，向量存储可关联稳定的 chunk UUID。KB-001 不建立索引、向量或发布表。
