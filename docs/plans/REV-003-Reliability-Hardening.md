# REV-003 · 可靠性加固与数据访问治理

2026-12-14 · DRAFT DELIVERED · 本地实现与验收通过，待独立复审及负责人验收。基线 dev 与远端 dev 均为 30eccb48c631a239f856a59920b26fe54cd8efd9，远端 main 为 1fbba98。开始时工作区干净，单一工作树，未见并行 PR。Claude 对 LOG-003A 的结论为 APPROVE WITH COMMENTS，以下优先级按负责人本轮要求。该结论不覆盖本次变更。

范围为 FR-LOG-02/05、FR-DET-02/04/05、FR-AI-01/09 的执行基础、NFR-REL-01、DR-02/03 和 AT-02/03/10 相关场景。保持批次接口、既有幂等键、固定规则及普通业务 Mock。没有部署、真实模型或原有数据库操作。

## A · 缺陷和实验证据

| 发现 | 核验结果 | 处理 |
|---|---|---|
| D-1 历史未来时间 | 已确认且实测。V011 正常历史加 2099 事件升 V012，原版本处理新 5 条得到 counted=0、late=5、future=0、alertsUpdated=0 | 追加 V013 纠正受污染水位。新一批 5 条全计入，更新 1 条告警，旧 5 条仍为 TOO_LATE |
| D-2 停机消耗尝试 | 原代码确认存在异常共用路径。新测试在第三次写完、提交前注入中断，真实 JDBC 回滚，告警为 0 | V014 + 独立条件释放，3 回到 2，重新领取后拒绝旧令牌。模拟断连保留 3 和当前令牌。未对旧进程做破坏性停机 |
| R-1 锁消耗租约 | 两个连接，A 持来源行锁 20 秒，旧版 B 等待 20015 ms 后 LEASE_LOST，RUNNING、attempt=1、已过期、来源未阻塞 | 同类持锁下新版约 2043 ms 返回 LOCK_TIMEOUT，回滚后恢复 PENDING、attempt=0，延迟 3 秒。完成事务未提交时另一连接跳过锁行 |
| O-1 / O-2 | 原 GET 共享锁和重试强锁已确认 | 只读一致快照，持用户 FOR UPDATE 仍能读。持状态 KEY SHARE 时 ADMIN 可重试，重复重试 409。停用及角色变化 401，越权读 404、写 403 |
| R-2 | 离线取接收时间 t，主机 A 事件 t+299s 合法，另一批主机 B 的 t−2s 比水位早 301s，旧策略 TOO_LATE。按接收时间封顶则 COUNTED | **已批准并实现**。V015 对齐历史水位，保留原窗口及已完成批次。封顶可能延后 ANO-001B 窗口封闭，仍需独立覆盖证明。LOG-003B 建议按稳定主机标识分源，OBS-001 统计每来源迟到比例和时钟偏差 |

**只读影响范围**。在 V012 合成副本先执行 [impact.sql](../../backend/src/main/resources/sql/detection/impact.sql)。加入 R-2 两个时钟样本后共 6 个来源，3 个关联来源，旧非法 3 条、已正确排除的未来事件 1 条、疑似误迟到 5 条、相关告警 0、分析快照 0。覆盖 2020 接收但事件为 2021 的历史偏差、仅非法事件时回到 NULL、V012 后新合法 COUNTED 参与重建及健康来源不变。独立历史升级样例保留 1 条告警和 1 份含 5 条证据的分析快照，通过 API 读取。没有扫描用户数据库，实际影响数量未知。历史统计可能仍有误，按[副本差异和审批方案](../DATABASE.md)处理，禁止静默重算或回放。

## B–D · 实施决定

- R-3 的共用调度和缺少分析续租经源码确认。三个独立消费者池，默认并发 2/1/1，数据库队列按空闲能力拉取。用 pg_locks 确认分析 SQL 受阻时索引完成，索引受阻时检测完成。两个 Repository 实例用独立连接验证跳锁，实际续约、错误令牌、截止和保存前撤权均已覆盖。线程心跳用可控替身测试。没有宣称测试过生产慢模型或网络分区。
- O-3 迁移三类导入、批次 GET 与 ADMIN 重试，补充 Nginx 提示。保留 HTTP 200 回执、401/403/404、409 和 CSRF。详见[缓存策略](../engineering/FRONTEND_SERVER_STATE_GUIDELINES.md)。
- 保留原生 JDBC、SqlLoader 与 Flyway。仅抽取 IngestBatchRepository 和 DetectionTaskRepository。服务保留事务顺序和状态机。见[数据访问规范](../engineering/DATA_ACCESS_GUIDELINES.md)、[ADR-003](../adr/ADR-003-PostgreSQL-Jobs-and-Detection-Ordering.md)。

## E · 验收与后续

[可重复检查](../engineering/QUALITY_STRATEGY.md)和[进度记录](../PROGRESS.md)覆盖构建、空库、历史升级、停机、并发、授权、前端和两种 Chrome 视口。可用日志包括任务 ID、等待和执行耗时、失败原因、LEASE_LOST、POLL_ERROR、DRAIN_TIMEOUT，尚无线上指标或容量结论。

AI-003 可在本地 Mock 上开发。在 DetectionQueue 完成事务内用 AlertChange 写持久化意图，验证失败回滚、去重、冷却及自动身份授权。真实外部调用仍受 ADR-004 和预算对账限制。R-4 归 PERF-001，O-4 归 LOG-003B 或 PERF-001，SSE 和 LISTEN/NOTIFY 归 REP-001 设计评估，jOOQ 按查询复杂度再议。保留 12 月 22 日冻结、29 日交付目标。若真实副本出现大范围历史统计偏差，先保障正确性并重新评估排期。
