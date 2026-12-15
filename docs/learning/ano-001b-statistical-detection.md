# ANO-001B · 从统计窗口到可复核的告警

2026-12-15 · FR-ANO-01～04、DR-08、FR-AI-09、AT-11。先阅读[离线算法](ano-001a-z-score.md)。本节关注如何在重试、迟到和多个规则同时命中时保持计算依据一致。

## 用一个例子串起来

一个来源在五分钟内发生六次 SSH 登录失败，每次来自不同的 IP。单个 IP 都没有达到固定规则的五次门槛。假设此前 30 个完整窗的计数为 0、1、2 循环十次，均值为 1，样本标准差约 0.830。当前 Z 为 6.021，因此产生一条覆盖全部 IP 的统计告警。

如果把六次失败改成同一个 IP，固定规则也会报警。调查人员仍能看到两条告警，但符合策略时只需要一次自动 Mock 分析。关联记录会明确展示原分析针对哪一条告警，避免把共享的六次失败说成十二次。

## 五个关键设计

1. **从覆盖和时间判断能不能算。** [DetectionQueue.complete](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionQueue.java) 持有来源锁，完成事件分类并计算新水位。[待处理查询](../../backend/src/main/resources/sql/anomaly/due.sql) 要求存在内部覆盖记录，窗尾不超过水位和数据库时间。显式 MISSING、INCOMPLETE 只写跳过记录。未声明覆盖时不生成记录。普通导入不能自行把采集故障变成零流量。
2. **先冻结输入，再发布结果。** [AnomalyDetector](../../backend/src/main/java/com/aisecurityloganalyzer/anomaly/AnomalyDetector.java) 使用同一事务，按事件时间选取 COUNTED，读取此前七天每窗当时可见的最高修订，冻结合格历史 ID。每次查询 64 个待处理窗，每 16 个窗检查取消并续租。SQL 负责计数，Java 计算样本标准差和分数。这样只需要传输聚合值，但须用集成测试核对 SQL 与 Java 的计数口径。
3. **按原始结果查证据。** [V017](../../backend/src/main/resources/db/migration/V017__statistical_detection.sql) 保存窗口、结果和事件引用。合法迟到数据追加新修订，早先的结果 ID、基线、事件列表及模型快照保留。超迟或重复事件不能产生新修订。统计告警只在对应计数改变且仍异常时更新指针。固定规则证据仍用原有 IP 谓词。
4. **事务化意图与自动去重。** 检测不等待模型返回。固定及统计告警与分析意图一起提交，[调度器](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AutomationService.java) 根据启用状态、严重度及指标开关决定是否处理。[共享查询](../../backend/src/main/resources/sql/analysis/shared-signal.sql) 只复用符合条件的当前自动分析，旧任务的成员与证据保持原样。独立统计告警会带上 v3 统计快照。策略默认关闭，自动执行只支持 Mock。
5. **区分历史结果和当前告警。** [查询接口](../../backend/src/main/java/com/aisecurityloganalyzer/anomaly/AnomalyController.java) 仅供 ADMIN 和 ANALYST 使用。列表含正常、异常和不可评分结果。按结果 ID 取详情可核对基线和分页事件 ID。前端[告警中心](../../frontend/src/features/alerts/AlertWorkspace.tsx)展示最新信号的均值、标准差、修订及 Z 阈值，在分析记录中可查看当时的评分依据。

## 本机复现

先在 backend 运行第一条命令，再从仓库根目录执行第二条。使用本机 Java 25、Python 3.15、PostgreSQL 19 与 pgvector 1.0.0。Maven 离线模式需要已有依赖缓存。

```sh
./mvnw -o -B -ntp -Pcoverage verify
python3 backend/scripts/check-core.py
```

[check-anomaly.py](../../backend/scripts/check-anomaly.py) 由核心脚本在临时库中启动，写入合成覆盖，随后通过带认证的 HTTP 接口导入日志并查询结果。查看 backend/target/core.txt 的 ANO 行。脚本不对已有用户库写入数据，也不需要真实云凭据。

| 用例 | 核对内容 |
|---|---|
| 无覆盖、完整零窗、缺失、未完整 | 未声明覆盖无结果，零窗参与基线，缺失或未完整返回空观测与空分数 |
| 迟到边界、重复提交 | 新增一条合法迟到事件后计数从 6 变为 7。旧详情和分析快照逐项不变。原键重试、换键重复、超迟事件不增加修订 |
| 同 IP 与跨 IP、HTTP 请求及 4xx | 固定和统计共用证据时复用任务。HTTP 请求量 7、4xx 量 6，两个统计告警共用一次自动分析 |
| 故障注入 | 第一次事务在完成时失败，第二次提交成功。66 个覆盖标记中 65 个达到水位，跨页后均为第一版，只有一条分析意图 |
| 访问控制 | 匿名读取被拒绝，非法分页和未知 ID 分别返回 400、404。分析员可查看统计告警，不能修改自动策略 |

本机 JUnit 94 项通过，17 个迁移、11 套集成及恢复专项通过。前端 13 项通过且构建成功，Chrome 1440×920 与 390×844 两个视口验证来源级告警及证据。16 个 SSH 留出样本的 F1 为 0.667，误报和漏报各一次。[统计报告](../evaluation/ano-001b.md)

## 限制与练习

目前只有测试夹具提供合成覆盖。持续采集的水位、空闲来源闭窗及持久化检查点留给 LOG-003B。历史迟到修订不会批量重算已经发布的后续结果。基线和证据保留增加存储开销，尚未测量持续负载。比例和不同 IP 数未进入本轮。

独立练习：在临时库增加一个来源，让前 29 个完整历史窗和一个缺失窗先到达，再增加一个真实完整零窗。断言前后样本数从 29 变为 30，并验证缺失窗始终没有被当成 0。

## 面试自检

- 为什么要求来源覆盖、水位和数据库时间三者同时满足？
- 如果查询直接取每个历史窗口的最新版，迟到事件会怎样改变旧报告？
- 同一来源的统计告警为何不能随意选择一个源 IP？
- 如果模型分析已完成，再出现共享同一证据的统计信号，如何避免改写历史？
- 如何在失败重试测试中验证没有多写分析意图？

建议提交信息 `feat(anomaly): persist window revisions and connect statistical alerts to mock analysis`
