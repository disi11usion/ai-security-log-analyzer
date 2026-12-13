# AI-002 · 真实 Embedding、LLM 与出站可靠性

本任务保留原编号作为总项，[AI-002A 本地替身与空间切换已验证](../learning/ai-002a-bge-m3.md)，[AI-002B 本地 Chat 适配与历史读取已验证](../learning/ai-002b-chat.md)，[AI-002C 本机替身账本与限流验证进行中](../learning/ai-002c-fixture-ledger.md)，真实验收待实施。复用 ENG-001/002 的验证入口与 QA-001 的 Mock/RAG 基线。相关决策见 [ADR-001](../adr/ADR-001-AI-Provider-Selection.md) 和 [ADR-004](../adr/ADR-004-Cloud-AI-Egress-and-Usage-Ledger.md)。

| 切片 | 开发与本地验收 |
|---|---|
| AI-002A · Embedding | 比较候选模型的维度、API/Spring AI 合同、价格、地区、许可及数据留存。实现 Embedding 适配器、隔离模型空间、向量重建与发布切换，用固定维度测试向量验证错误维度和空间隔离。真实向量和检索对比须待出站放行。Cloudflare 的候选入口见 [BGE-M3](https://developers.cloudflare.com/workers-ai/models/bge-m3/) |
| AI-002B · Chat | 通过 Spring AI ChatModel 连接本机 HTTP 替身。版本化 System Prompt，按白名单组装日志证据及已发布共享知识正文。保持输出结构、事实及引用校验，表达替代解释和不确定性。模型无执行工具。测试数据注入、非法响应与旧结果兼容 |
| AI-002C · 出站与可靠性 | 校验目标、用途、身份、内容与权限，复核活动空间、发布指针及可见性。验证最小化、Tokenizer/最终请求上限、原子预算预留、用量账本、超时、并发、429、未知结算和有界重试。通过本机测试验证依赖失败的降级、脱敏日志及调用、失败、限流、预算异常的最小诊断 |
| AI-002D · Workers AI | [Stage A](../learning/ai-002d-cloudflare.md) 已在本机验证固定场景、手工门禁、HTTPS 客户端的本地 HTTP 合同和 V011 账本。真实 HTTPS、实际计量和质量待验 |

[Stage B](../AI-002D-CLOUDFLARE.md) 先申请两条合成文本的一批 Embedding、最小 Chat 和结构化分析各一次。Stage C 先申请独立小语料索引，再申请完整 QA-001 对比。Stage D 从少量案例开始，按[模板](../evaluation/ai-002d-template.md)评审后再决定是否扩展。保留 12 月 22 日冻结和 29 日交付目标，授权未到时用 Mock 完成业务回归。

实际调用须在 A/B/C 相关本地门禁与最小诊断通过后，取得负责人对供应商、模型、发送字段/语料、数据政策和硬预算的单独授权。未获授权时使用 Mock 和受控替身，真实模型、维度实测、质量与成本记为待验。初期不使用 AI Gateway。应用直接执行出站控制、预算记账和限额。

授权后用独立空间生成真实向量，以相同语料、划分与检索配置对比 QA-001；对 Chat 输出独立评审上下文相关性、事实支持、引用完整性、误报解释和不确定性，保存分歧、计量与失败记录。核验知识撤回后的引用与可能复述正文的叙述遮蔽，数据库留存按权限和策略执行。完整监控与追踪由 OBS-001/002 完善。
