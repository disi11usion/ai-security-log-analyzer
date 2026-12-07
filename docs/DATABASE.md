# 数据库设计

当前本地演示通过 [V001](../backend/src/main/resources/db/migration/V001__local_log_demo.sql) 创建三张业务表，通过 [V002](../backend/src/main/resources/db/migration/V002__enable_pgvector.sql) 启用 `vector` 扩展。先用 Flyway 支持实际交付的功能，后续按功能增加迁移。[INIT-005 原始设计及 SQL](archive/init-005/DATABASE.md) 保留为参考。

| 表 | 用途 |
|---|---|
| `log_source` | 来源键唯一。首次导入时登记来源 |
| `security_event` | 记录事件时间、接收时间、事件类型、源 IP 和可选外部事件 ID。同一来源下外部事件 ID 唯一 |
| `security_alert` | 同一规则、来源、源 IP 和窗口起点唯一，保存当前窗口命中数 |

小批量导入和规则计数在同一事务执行。导入以来源行锁串行化同源请求，两个同时到达的小批次不会各自错过阈值。UTC 窗口按实际入库的事件时间计算。证据按相同来源、IP、事件类型和窗口查询，列表和证据目前各返回最多 100 条。无外部事件 ID 的重复输入分别计数。

初版用确定性 SSH 规则接收合成 JSON。认证、更多解析器、告警调查及留存会随功能逐步补齐。向量字段和索引随知识库功能引入。若实验库曾应用原始草案 SQL，使用独立空库验证当前迁移。
