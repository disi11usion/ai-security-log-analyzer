# AI-003 · 从告警到自动分析

目标是让固定规则告警在管理员允许时自动完成取证、检索、Mock 推理及校验。跟踪 UC-05、FR-AI-01/09、DR-09 和 AT-12。真实云端和异常指标尚未接入。

## 沿一条告警读源码

1. **避免丢任务。** [DetectionQueue.complete](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionQueue.java) 在告警 upsert 后写[分析意图](../../backend/src/main/resources/sql/detection/analysis-intent.sql)。若仅在提交后发内存通知，进程可能在两步之间崩溃。Transactional Outbox 把告警和待办记录放进同一事务。最后的租约条件写入失败，二者一起回滚。模型故障不会阻塞已提交的检测。
2. **区分重复与变化。** [IntentWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/IntentWorker.java) 在短事务内领取意图。[AutomationService](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AutomationService.java) 先核对版本、规则和最新计数，再对[有直接交集的成员](../../backend/src/main/resources/sql/analysis/group.sql)排序并计算 SHA-256。组、成员修订、模型与提示版本组成自动任务唯一键。主告警证据另有完整快照指纹。自动分析没有管理员账号，人工请求按照告警、用户和请求键去重，重分析另用 parentId 指向所选历史。
3. **限制分析频率。** 一个 SSH 窗口首次达到 5 条会触发。若门槛为 3，后续达到 6 条只记 BELOW_DELTA，达到 8 条就有资格再次分析。冷却未结束时记录 COOLDOWN 和最早可执行时刻。期满若已变成 10 条，8 条的旧意图会标为 SUPERSEDED。比较基准是上次入队的成员快照，新增命中可以跨批累积。
4. **处理停用和并发。** [AnalysisRepository](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/repository/AnalysisRepository.java) 依靠事务级建议锁和有效租约限制并发。[准入 SQL](../../backend/src/main/resources/sql/analysis/admit.sql) 在获得锁后的独立语句中读取分钟和 UTC 日月用量，按租约登记一次，避免两个消费者都看到剩余最后一个名额。任务在检索、Mock 和成功提交时重新检查身份或策略。结果保存和策略修改互斥，先完成的事务决定是否接受旧结果。
5. **限制证据与权限。** 同一时间段出现 120 条 HTTP 请求，其中 20 条是 4xx，两个规则都达到阈值。若两条告警确实共享同来源和 IP 的 4xx 事件，只建一次组任务。模型和引用以 4xx 主窗口为准，不能声称有 140 个独立请求。自动检索仅使用共享知识，历史详情复核撤回。界面见[管理员策略](../../frontend/src/features/analysis/AutomationPanel.tsx)和[分析记录](../../frontend/src/features/analysis/AlertAnalysis.tsx)。

## 如何观察

在 AI 分析页以管理员启用策略，导入新来源合成样本。查看告警历史中的 automation、triggerKind、policyVersion、memberCount 和状态。观察失败可以在隔离库执行以下只读汇总，避免打印原始事件或模型内容。

```sql
SELECT i.policy_version, i.state, i.reason, a.status, a.reason_code, count(*)
FROM analysis_intent i LEFT JOIN alert_analysis a ON a.id=i.analysis_id
GROUP BY 1,2,3,4,5 ORDER BY 1,2;
```

## 测试与局限

[复测方法](../engineering/QUALITY_STRATEGY.md)。2026-12-14 在隔离 PostgreSQL 19 上验证 V001–016。66 项 JUnit、13 项 Bun、10 套集成、回滚与租约专项、Cloudflare 本地替身通过。Chrome 1440×920 和 390×844 通过策略、自动结果、人工重分析及切换账号测试。模拟成员写入连续失败三次时，原告警仍可查，分析任务没有部分提交。更改策略后旧任务无法保存成功结果。

单组织和单个有效分析租约便于理解一致性，代价是吞吐量有限。当前限额按本地尝试计数，不能替代真实供应商的 Token 与金额预算。成员修订依赖计数只增和固定规则，统计修订、重算或删除数据时需要扩展。未验证大规模积压、生产多节点或真实出站。

## 独立练习

为两个同来源的 HTTP 告警构造三个样例，分别为同一分钟直接共享 4xx、不同分钟且没有共享事件、相同 IP 但不同来源。在隔离库断言任务数应为 1、2、2，再交换两条意图的消费顺序验证结果。

## 面试自测

1. **为什么告警成功后不能只发内存事件？** 进程崩溃可能丢失事件，同事务持久化意图后可恢复。
2. **为什么分开存策略版本和分析唯一键？** 版本用于授权和审计。只修改限额或启停不应再次为相同证据创建等价任务。
3. **为什么需要多次检查策略？** 告警入队后管理员仍可停用，领取、检索和写回之间都存在时间差。
4. **冷却和频率上限有什么区别？** 冷却按组延迟合格的新修订，频率限制按主体或全局控制尝试数量，超限任务记录跳过原因。
5. **数据库防重能否保证外部调用只收费一次？** 不能。外部调用已完成而响应丢失时，必须保留不确定账目并对账。

建议提交信息 `feat(analysis): orchestrate policy-driven mock analysis from alert revisions`。
