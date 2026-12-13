# AI-002D · 如何验证真实适配器而不发送真实数据

基于 dev 的 a75d893，2026-12-13。对应 FR-AI-02～07、FR-KB-02～04、NFR-SEC-03、NFR-COST-01 和 AT-05～08 的本地部分。阅读时将[官方契约与授权清单](../AI-002D-CLOUDFLARE.md)和[评估模板](../evaluation/ai-002d-template.md)放在手边。

## 一、Java HTTP Client 和完整调用时限

[CloudflareTransport](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareTransport.java) 只接收固定枚举。账号必须是 32 位十六进制数，路径由场景确定。Java 25 自带 HttpClient 提供 TLS、禁用代理与重定向、异步取消和有上限的响应订阅。与再引入一套 Spring HTTP 客户端配置相比，两个兼容端点只需一条短传输路径。独立评估每次新建客户端，接受额外建连开销来隔离凭据和连接状态。

仅设置读取超时会遗漏慢速持续响应。代码从创建客户端前用单调时钟计时，连接至多 3 秒，发起请求后对包含完整响应体的 Future 等待剩余时间，20 秒截止后取消，最后关闭客户端。256 KiB 响应上限在订阅时执行。一次性请求体、明确的 JVM 开关和 HTTP/1.1 限制隐式重发。超时不能证明上游未处理。

## 二、Spring AI 适配与配置

[CloudflareSmoke](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareSmoke.java) 通过构造器注入环境、账本和空间仓库。使用一次性非 Web 进程，审批 UUID 和手工确认限定一次执行。[ProbeExecutor](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/ProbeExecutor.java) 把同一套预留和结算逻辑包装在两类适配器外。服务端不接收任意目标或调用者提供的真实上下文。

- [CloudflareEmbeddingPort](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/embedding/CloudflareEmbeddingPort.java) 要求供应商、模型、修订、预处理、维度以及固定合成文本全部一致。复用 BgeM3EmbeddingModel 和 SpringAiEmbeddingAdapter 检查顺序、完整性与范数。真实空间保持未激活。
- [CloudflareChatProbe](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CloudflareChatProbe.java) 通过 [CompatibleChatModel](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CompatibleChatModel.java) 调用 ChatModel。JSON 用户数据和系统指令分离。结构化场景复用上下文构造器与 AnalysisOutputValidator。语义支持需要人工评估。
- Web 业务仍使用已有的 Mock 或本机替身，继续按原流程检查知识撤回、可见性和别名。真实试运行不受异步任务租约重领影响，也不能从日志或知识库抽取正文。

## 三、Token、Neurons 与实际费用

[Scenario](../../backend/src/main/java/com/aisecurityloganalyzer/model/cloudflare/Scenario.java) 用 BigDecimal 记录价格快照。分析场景按 4096 输入和 2000 输出预留，计算为 (4096 × 5500 + 2000 × 36400) / 1000000 = 95.328 Neurons。模型实际分词与模板费用未知，字节筛选无法替代 tokenizer。当前只允许对事先固定的少量合成文本申请授权。

[Receipt](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/Receipt.java) 独立读取整数用量，检查总量关系，推理明细单列。实际 Token、按费率估算的 Neurons、平台确认值和付费账单是四种不同证据。免费额度仍有机会成本。

## 四、并发预算、未知用量及对账

[CloudflareLedger](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareLedger.java) 使用 PostgreSQL 事务锁。先锁，再由一条新语句读取已提交数据并条件插入，避免两台 JVM 同时花掉最后一份余额。网络期间锁已释放。滚动分钟、UTC 日、UTC 月、全局在途数量各自独立。唯一审批与场景组合阻止重放。

拿到有效回执就先结算，随后单独记业务验证。模型给出错误引用仍可能消耗额度。普通超时、缺失用量或结算中断不能按零处理。未确认前保留预留。超额如实记下并暂停。对账需要外部证据和操作人，详见[数据库说明](../DATABASE.md)。初期以低吞吐量换取逻辑简单，后续需验证大表查询成本和故障恢复。

## 五、怎样判断是否值得选择

先确认兼容端点接受参数、维度正确、输出可验证且价格可控，再在固定数据上比较 QA-001。检索相关性、引用语义和每个有效结果的成本分别评估。结构校验通过只能说明格式和部分事实一致。未经授权不得利用反复调用筛选成功结果。

## Stage B 首次实测与回归

[首次实测](../evaluation/ai-002d-stage-b.md)中，HTTP 200 和两条 1024 维结果证明了接口可达。账本仍然暂停，因为 HTTP 成功无法确定计费用量。若将缺失的 usage 当作零，每次请求都会释放预留，最终可能绕过预算。若把预留当成实耗，又会丢失对账差异。

[Receipt](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/Receipt.java) 在校验前只记录结构计数和标志。[CloudflareChecks](../../backend/src/test/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareChecks.java) 用两个本地构造的 1024 维向量复现缺失用量的情况，断言预留仍在、实际用量为空且两个 Chat 场景均被拒绝。37 项单测、四套回归和账本检查通过。建议提交信息为 `test(ai): cover missing Workers AI embedding usage and log response shape`。

### 对账和第二步验证

1. [回执解析](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/Receipt.java)用 Optional.empty 表示模型匹配且没有用量的 Embedding。损坏的用量会抛出已脱敏的异常，避免把异常数据当作缺省。
2. [执行器](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/ProbeExecutor.java)先写 UNKNOWN，再进行向量校验。正常向量和重复 index 的向量分别产生 VALID 和 INVALID，两者均需对账。写入独立复核记录后可以继续下一个场景，同一审批仍不能重复发送。
3. GLM 实测中 PING 有效，ANALYSIS 用量有效但业务无效。两次都发生消耗。关闭额外推理的请求参数未改变输出上限，也不能替代用量回执。
4. [输出校验器](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisOutputValidator.java)新增枚举错误分类，避免把包含输入片段的异常或模型正文写入日志。该变更晚于本次实测，无法追溯本次失败字段。

最终通过 40 个单测、四套集成及本机 Cloudflare 专项。覆盖缺省和畸形回执、重复向量索引、复核后防重放、工具调用和错误分类。建议提交信息为 `fix(ai): reconcile missing embedding usage and verify bounded GLM probes`。

### GLM v2 如何减少输出歧义

1. [GlmAnalysisPrompt](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/GlmAnalysisPrompt.java) 把已知观察值、空知识列表与局限放入 JSON 模板，动态数据只在 user 消息中。使用显式空串让模型知道哪些内容可填写，代价是输入长度增加。
2. [CloudflareChatProbe](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CloudflareChatProbe.java) 先运行共用校验器，再检查 v2 的单条引用、数组长度和局限顺序。模型必须自行返回合格结果，避免自动修补掩盖错误。
3. 真实响应触发 FIELDS，说明 JSON 解析后顶层结构不满足契约。后加的 FieldMismatch 只报告对象标志、template 包装标志、本地已知的缺失键和额外键数量，避免模型把未知字段名当作日志输出通道。
4. [测试](../../backend/src/test/java/com/aisecurityloganalyzer/analysis/application/GlmAnalysisPromptTest.java) 尝试篡改统计、引用和局限。离线通过证明校验行为符合预期，模型的生成稳定性仍需单独评估。[单次验证记录](../evaluation/ai-002d-stage-b.md)保留真实失败。

独立练习可用本地替身返回一层 template 包装，再返回含私密键名的对象，断言两者都被拒绝且日志不包含私密键名。面试时尝试解释 JSON 可解析、字段符合契约、事实有证据支持这三个条件分别如何验证。

建议提交信息为 `feat(ai): constrain GLM SSH analysis with a versioned JSON template`。

## Stage A 验证记录

- 在 backend 运行 `./mvnw -o -B -ntp -Pcoverage verify`，37 个 JUnit 测试通过。包括[配置、定价、响应和网络边界](../../backend/src/test/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareTest.java)。单测行覆盖 31.83%，分支 35.63%，不含外部 JVM 集成覆盖。
- 根目录执行 `python3 backend/scripts/check-core.py`。原四套隔离回归通过，11 个迁移。新增[本机 HTTP 替身](../../backend/scripts/cloudflare_fixture.py)和[独立 JVM 检查](../../backend/src/test/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareChecks.java)通过。覆盖 V010 升级、四种请求、未知用量阻断、超额、重复结算、跨期和并发。无终端的打包程序被拒绝。
- frontend 的 `bun test` 4 项和 `bun run build` 通过，保留主包体积提示。未执行真实请求或远端 CI。真实质量、Tokenizer、供应商限额与区域政策适用性仍待确认。

## 独立练习

在隔离数据库中给同一审批下的 PING 连发两个请求，分别断言只有一次发送、另一请求被拒绝，以及成功后再次发送仍被拒绝。先写失败测试，再验证唯一约束和事务隔离各解决哪部分问题。

## 面试自测

1. 连接、读取和端到端截止时间分别限制哪个阶段？
2. 如何在保持 Spring AI 接口的同时阻止用户决定目的地与发送内容？
3. 为什么不能把 reasoning_tokens 直接加到所有 completion_tokens 上？
4. 两个进程同时预留时，为何锁与查询要分成两条语句？
5. 当 JSON 格式正确但引用无法支持结论时，如何记账和评价质量？

建议提交信息为 `feat(ai): integrate Cloudflare Workers AI with guarded token and neuron accounting`。
