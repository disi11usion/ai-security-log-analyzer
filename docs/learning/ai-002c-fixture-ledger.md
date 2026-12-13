# AI-002C · 在本机验证模型调用额度

2026-12-13，基于 `dev@0264db4`。对应 ADR-004、FR-AI-05、NFR-COST-01 和 AT-06 的本地替身部分。目标是让一次 HTTP 尝试有一笔可核验的预留，即使响应丢失也不会把可用额度算多。

## 代码入口与取舍

1. **固定目的地。** [LoopbackFixture](../../backend/src/main/java/com/aisecurityloganalyzer/common/LoopbackFixture.java) 为索引、检索、Chat 固定回环地址、路径与模型标识。禁用代理和跳转，序列化后再检查字节数。四个并发许可只覆盖单个 JVM。默认本地 Mock 不发 HTTP 请求，也不产生账本记录。
2. **数据最小化。** [FixturePrivacy](../../backend/src/main/java/com/aisecurityloganalyzer/model/FixturePrivacy.java) 让 Chat 按行遮蔽，Embedding 遇到敏感样例整批拒绝，以免脱敏后索引与原文不一致。查询归一化可能去掉邮箱分隔符，需在提取词项前检查原文。现有上下文构建器核对共享资格、活动空间和发布指针，工作器在 Chat 调用前再次检查账号版本。
3. **并发预留。** [FixtureLedger](../../backend/src/main/java/com/aisecurityloganalyzer/model/FixtureLedger.java) 先获取事务级 advisory lock，再以 READ COMMITTED 的下一条语句读取已提交余额并插入。独立事务提交后才发送，网络等待不占用预算锁。按 UTC 日、月分别限制 64 MiB、256 MiB，月内最近一分钟最多 120 条预留。这些是本地合成测试值。按月扫描适合当前规模，后续应评估按账期维护汇总。
4. **结算状态机。** [V010](../../backend/src/main/resources/db/migration/V010__fixture_usage_ledger.sql) 的每条记录预留请求体字节数加最大响应体字节数。确定未发可释放，准备发送先持久化 SENDING。成功按双向载荷字节结算，即使随后输出结构校验失败也记录传输。超时或普通 429 留在 UNKNOWN，保留全额。进程退出留下的 RESERVED 和 SENDING 同样占用额度。
5. **有界重试。** [VectorRetrievalService](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/VectorRetrievalService.java) 仅对替身明确声明未处理且 Retry-After 为 0 的查询退避 100 ms，复核账号、活动空间及可见索引后最多再试一次。两次分别申请额度。其他 429、跳转及未知发送结果不在传输层重发。日志记录尝试 ID、状态和结果码，预算拒绝记录用途。

## 验证与复现

在仓库根目录执行以下命令。需要本机 PostgreSQL 19、pgvector 1.x 和已缓存的 Maven 依赖。

```sh
(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)
python3 backend/scripts/check-core.py
```

本次 29 个 JUnit 测试通过。四套独立库均应用 10 个迁移，HTTP 套件共 22.8 秒。测试设计如下。

- [检索](../../backend/scripts/check-vector-retrieval.py) 保留只够一次最坏响应的剩余额度，两个会话并发查询，一个成功、一个拒绝。检查敏感查询没有预留，超时和普通 429 保留未知用量，明确未处理的 429 只记两次尝试。
- [分析](../../backend/scripts/check-mock-analysis.py) 核对 Chat 成功结算和 429 未知用量。测试进程单独提高日额度，填满月额度后验证任务跳过且没有新增尝试。纯 Mock 账本为空。
- [测试入口](../../backend/scripts/check-core.py) 检查成功、限流、超预算诊断和合成敏感标记，不把原始应用日志发布为 CI 产物。

## 限制与下一步

真实供应商的 Tokenizer、输出 Token 上限、价格版本、真实用量回执、未知用量对账和跨进程并发控制仍待验证。字节配额无法证明真实费用上限。正则只覆盖部分合成样例。未接入真实网关、生产监控或云端模型。任何真实调用须另行授权。

独立练习是为月界前后的两笔预留写数据库测试，验证跨 UTC 月后上一月的 UNKNOWN 只占上一月额度。

面试自测

- 为什么要把获取锁和读取余额拆为两条语句？
- 请求超时后直接释放额度有什么风险？
- 为什么成功传输与有效模型输出需要分别记录？
- 如果应用扩成两个实例，哪些限制仍有效，哪些会放宽？

建议提交信息为 `feat(ai): guard loopback model calls with atomic usage reservations`。
