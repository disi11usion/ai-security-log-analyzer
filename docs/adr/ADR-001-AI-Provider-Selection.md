# ADR-001 — 云端 AI 供应商与成本控制

- 日期：2026-12-06
- 状态：2026-12-13 已确认首选供应商和仅限免费套餐，实际调用待逐次授权
- 关联：FR-AI-02/05/06、FR-KB-02/04、NFR-COST-01、NFR-SEC-03

## 背景

个人学习项目应尽量降低 API 支出，不需要本地运行大模型。规则引擎先检测，模型只分析选择的告警。Chat 和 Embedding 均需支持云端 API。

## AI-002D 当前决策

负责人确认首选 Cloudflare Workers AI Free。向量使用 [BGE-M3](https://developers.cloudflare.com/workers-ai/models/bge-m3/)，对话使用 [GLM-4.7-Flash](https://developers.cloudflare.com/workers-ai/models/glm-4.7-flash/)，经 OpenAI 兼容端点直连。[原 Qwen 候选](https://developers.cloudflare.com/workers-ai/models/qwen3-30b-a3b-fp8/) 标注 2026-11-20 弃用，不作为默认或自动回退。付费上限为 0 USD，无充值、升级或 Gateway。已批准[本轮最小合成试运行](../evaluation/ai-002d-stage-b.md)，语料重建和生产接入尚未批准。

[计价及验证依据](../AI-002D-CLOUDFLARE.md) 按 2026-12-13 官方 Neurons 表记录。能否达到质量目标、账户可用性、地区与留存适用性仍待验证。下文保留早期方案演变，旧预算和供应商建议不再作为执行依据。

## 历史建议决策

初期优先考虑 OpenAI 单一供应商，使用低价 Chat 模型和 `text-embedding-3-small`（候选默认 1536 维）；DeepSeek 作为后续备用 Chat 供应商，不在 MVP 阶段提前实现多供应商切换。Gemini 也是可评估方案。通过 Spring AI 的 ChatModel/EmbeddingModel 等抽象隔离供应商。

上次讨论的候选 Chat 模型标识为 `gpt-6-luna`，备用为 `deepseek-flash`。这些标识、实时价格、地区/账户可用性以及 Spring AI 兼容性尚未通过实际 API 验证，不应直接作为已锁定的运行配置。选择前核对官方模型列表、定价和数据政策，并执行小规模结构化输出测试。

## 预算建议（USD）

| 配置 | 建议初值 |
|---|---|
| 初始充值 | $5–10（视供应商实际充值规则） |
| 月度应用预算 | $10（用户尚未批准） |
| 每日分析次数上限 | 100 |
| 单次输入 Token 上限 | 8,000 |
| 单次计费输出 Token 上限 | 2,000 |
| 默认检索 Top-K | 5（SRS 上限 10） |
| CI / 普通开发测试 | Mock Provider |

费用公式：Chat = (输入 Token × 输入每百万单价 + 计费输出 Token × 输出每百万单价) / 1,000,000；Embedding 按实际计费 Token 与对应单价计算。重试、推理 Token、税费及其他收费需另计。

示例：若某候选模型输入/输出单价分别为 $0.10/$0.50 每百万 Token，单次 4,000 输入及 1,000 计费输出，则 1,000 次分析约 $0.90。若 Embedding 假设为 $0.02/百万 Token，再加入一百万 Token，总计约 $0.92。这只是上次讨论的假设价格演算，不是已验证的报价或实际支出。

## 实现方向

- 所有模型调用（含 Embedding、重试）纳入用量与预算记录；缺失用量时标识未知并采取保守限制。
- 后端控制输入/输出、并发与次数；预算不足拒绝新调用。并发预算预留、结算及月度时区在详细架构中确认。供应商侧限额作为补充，不当作绝对硬上限。
- 记录模型、Prompt 版本、Token 用量、时延、状态和估算费用。拟新增 `ai_usage_records` 或等效数据实体；物理方案由 INIT-005 决定。
- 使用合成数据、字段白名单、脱敏和出站拒绝策略，Chat/Embedding 都适用。不向前端暴露 API Key，不依赖模型自主处置。
- 切换 Embedding 模型或维度时采用独立检索空间或重建索引，避免混合不兼容向量。

## 待验证与批准

模型标识及可用性、最新单价、数据留存/训练政策、结构化输出质量、实际账户计费方式、Spring AI 依赖兼容性、预算及检索参数。最终决定前不将候选模型写成已确认需求。

官方核验入口：
- https://platform.openai.com/docs/models
- https://openai.com/api/pricing/
- https://api-docs.deepseek.com/
- https://ai.google.dev/gemini-api/docs/pricing

## AI-002A 候选复核（2026-12-12，仍为 Proposed）

| 核对项 | Cloudflare Workers AI | OpenAI |
|---|---|---|
| 候选与接口 | [@cf/baai/bge-m3](https://developers.cloudflare.com/workers-ai/models/bge-m3/)，先验证 [OpenAI 兼容接口](https://developers.cloudflare.com/workers-ai/configuration/open-ai-compatibility/) `/ai/v1/embeddings`，不混用原生 run 的 text 请求格式 | [text-embedding-3-small](https://developers.openai.com/api/docs/guides/embeddings)，`/v1/embeddings`，同样可桥接 Spring AI EmbeddingModel |
| 维度与许可 | [BAAI 模型卡](https://huggingface.co/BAAI/bge-m3) 标注 dense 1024 维、MIT、8192 tokens。托管模型页列 60000 tokens，含义和实际批量上限待核，不能直接据此放行长输入。服务条款另计 | 默认 1536 维，可缩短。托管 API 按 [服务协议](https://openai.com/policies/services-agreement/) 使用 |
| 每百万输入 Token 参考价 | 模型页 USD 0.0118，[价目表](https://developers.cloudflare.com/workers-ai/platform/pricing/) USD 0.012 或 1075 Neurons。每日免费额度受账号总用量影响 | [标准价 USD 0.02](https://developers.openai.com/api/docs/models/text-embedding-3-small) |
| 数据与地区 | [数据政策](https://developers.cloudflare.com/workers-ai/platform/data-usage/) 对标准无状态推理声明不训练、处理完成后不保留内容，运营元数据、法律义务和有状态功能有例外。未确认本账号处理地区和驻留承诺 | [数据控制](https://developers.openai.com/api/docs/guides/your-data/) 默认滥用监测日志可能保留最多 30 天，法律例外、零留存资格及项目所在地区另核 |

候选优先级依据多语言、价格和既有兼容接口。两家均未实测账号权限、地区可用性、延迟、质量、实际维度和账单。不得把价目表写成已批准的预算。正式选择前须固定 QA-001 语料和检索参数，在独立真实空间重新索引并比较 Hit@5、引用质量、失败率及用量。

本地替身不经过 Gateway。未来如采用 AI Gateway，须复核[日志默认开启及例外](https://developers.cloudflare.com/ai-gateway/observability/logging/)、[缓存默认关闭](https://developers.cloudflare.com/ai-gateway/features/caching/)和[请求重试配置](https://developers.cloudflare.com/ai-gateway/configuration/request-handling/)，禁用正文保存、缓存和隐式重试，按 ADR-004 逐次预留。尚未调整账号设置。
