# AI-002D · Cloudflare 配置、计量与最小授权

2026-12-14 悉尼时间复核。负责人已选择 Workers AI Free，并授权本轮最小合成验证。[Stage B 首次实测](evaluation/ai-002d-stage-b.md)已完成三次请求。BATCH 已对账，PING 通过，ANALYSIS 未通过业务校验。另行授权的一次 v2 分析在顶层字段校验处失败。两轮均不得重放。默认 Mock、本机回环替身和单独的人工评估是三个入口。Web 应用没有真实发送路径。无需 Worker、Gateway、Vectorize、D1、AI Search 或额外付费服务。

## 支持证据

| 核对项 | 官方记录 | 本地契约与待验项 |
|---|---|---|
| 鉴权及路径 | [REST 认证](https://developers.cloudflare.com/workers-ai/get-started/rest-api/) 和 [OpenAI 兼容接口](https://developers.cloudflare.com/workers-ai/configuration/open-ai-compatibility/) | 固定 HTTPS、账号路径、Bearer 和两个 POST 路径。替身无凭据。Embedding 和两次 Chat 均返回 HTTP 200 |
| 向量 | [Cloudflare BGE-M3](https://developers.cloudflare.com/workers-ai/models/bge-m3/) 标注 60,000 上下文。[BAAI 模型卡](https://huggingface.co/BAAI/bge-m3) 列出 1024 维、8192 长度 | 首次两条短文本返回匹配的模型 ID、两条带 index 的 1024 维结果。没有可解析的 usage 对象，未进入 index 唯一性、有限值及非零范数校验。批量上限未知 |
| 对话 | [GLM-4.7-Flash](https://developers.cloudflare.com/workers-ai/models/glm-4.7-flash/) 标注 131,072 上下文、推理、max_completion_tokens、response_format、choices 和 usage | 非流式，单条 assistant，finish_reason 必须为 stop。仅读取最终 content，不记录 reasoning_content。拒绝工具和函数调用。推理开销是否完全包含在输出上限仍待验证 |
| 结构化结果 | [JSON Mode](https://developers.cloudflare.com/workers-ai/features/json-mode/) 的模型清单没有列出此 GLM | 三次 Chat 实测均接受 json_object 参数，PING 符合预期，分析未通过业务校验。未启用 JSON Schema。若拒绝则停止，另行评估纯提示词 JSON，不自动降级或切换模型。所有分析保留别名、观察事实、证据及引用校验 |
| 数据 | [Workers AI 数据政策](https://developers.cloudflare.com/workers-ai/platform/data-usage/) | 标准无状态推理按处理需要使用内容，不用于训练。存在例外和操作元数据保留，不能推断所有数据均不留存。只允许本页列出的合成文本，不发实际日志、知识库、用户、IP、路径或密钥正文 |
| 错误 | [错误表](https://developers.cloudflare.com/workers-ai/platform/errors/) | 429 中 3036 表示免费额度耗尽，3040 表示暂时容量不足，其他限流单列。所有错误均停止，不重试，不购买额度。即使已人工对账，3036 当日仍阻止发送 |

## Stage B 实测后的处理

- Embedding 模型匹配、无错误且 usage 缺失或为 null 时，先冻结预留，再执行完整向量校验，单独记录业务有效性。无论向量是否有效，命令均以非零状态退出并要求复核。对账须有平台证据，取值有歧义时保持冻结。错误模型、损坏的用量及缺少用量的 Chat 不进入兼容路径。
- 首轮 GLM 的两个场景请求 `chat_template_kwargs.enable_thinking=false`，参考[模型参数](https://developers.cloudflare.com/workers-ai/models/glm-4.7-flash/)、[Cloudflare 参数说明](https://developers.cloudflare.com/agents/models/ai-sdk/)及[模型模板](https://huggingface.co/zai-org/GLM-4.7-Flash/blob/main/chat_template.jinja)。保留原输出上限。两次均未观察到非空推理正文，回执未单列推理 Token，不能推断为零。GLM 可接受空 tool_calls 数组，非空或类型异常的调用一律拒绝。
- 保留首次结果。后续的结构化校验仅记录预定义错误类别，禁止记录提供方原文。禁止根据本轮结果放开普通业务。

## 配置

普通开发保持 [backend/.env.example](../backend/.env.example) 的 Mock 配置。Spring Boot 支持从工作目录的 .env 和 backend/.env 加载非敏感选项。两处都被 Git 忽略。令牌和账号仅由独立进程环境注入，不写入 .env、命令行参数、测试结果或前端。令牌仅在终端确认后才由传输构造器使用。

| 变量 | 普通开发 | 受控试运行 |
|---|---|---|
| AI_PROVIDER | mock | cloudflare |
| AI_CLOUD_ENABLED | false | true |
| AI_EMBEDDING_MODEL | @cf/baai/bge-m3 | 同左 |
| AI_CHAT_MODEL | @cf/zai-org/glm-4.7-flash | 同左 |
| CLOUDFLARE_ACCOUNT_ID | 不设置 | 指定 Free 账号的 32 位十六进制 ID |
| CLOUDFLARE_API_TOKEN | 不设置 | 仅指定账号的 Workers AI 专用密钥，由负责人在本机安全注入 |

云端开关和模型错误、启用任一替身端口、缺少终端、显式 HTTP/TLS 调试、允许 HTTP 自动重试或禁用主机名验证都会使试运行拒绝启动。禁止抓包、代理、调试代理、日志增强和命令回显。普通业务不得靠开关直接改用真实推理。

## 计价快照与边界

版本 `workers-ai-2026-12-13` 来自 [官方计价表](https://developers.cloudflare.com/workers-ai/platform/pricing/)。Free 账号共享每天 10,000 Neurons，00:00 UTC 重置，耗尽停止。应用使用 8,000/日、240,000/月、50 次 Chat/日、每分钟 60 次、同时最多 2 次，实际付费预算 0 USD。其他应用会在本账本之外消耗同一账号配额。每次试运行前必须复核套餐、余量和价格，当前实现于 2026-12-29 UTC 结束后拒绝使用此快照。

按每百万 Token，Embedding 输入为 1075 Neurons，GLM 输入为 5500、输出为 36400。按上述 Neurons 单价计算，估算等值美元为 Neurons × 0.011 ÷ 1000。模型页和平台表的美元展示精度不同，避免将两个美元报价混算。等值金额不能视为 Free 账单。推理明细单列，暂按 completion_tokens 包含其明细计算，避免重复计入。回执缺失、推理明细超过输出或报告超预留时停止并要求核账。

首轮历史预留如下。

| 场景 | 固定内容 | 预留输入 / 输出 Token | 预留 Neurons |
|---|---|---:|---:|
| BATCH | Synthetic SSH login failure. 和 Synthetic HTTP status 404. | 256 / 0 | 0.2752 |
| PING | 固定指令要求仅返回 ok 为 true 的 JSON 对象，用户输入为 {"test":1} | 512 / 128 | 7.4752 |
| ANALYSIS | 固定系统提示词、合成 SSH 规则、5 分钟 5 次、E1–E5、空知识、证据局限 | 4096 / 2000 | 95.3280 |
| 总计 | 最多三次 HTTP，无重试 | 4864 / 2128 | 103.0784 |

**103.0784 是计划预留量，不能作为供应商保证的最大用量。** 等值约 0.001134 USD。请求校验使用最终 UTF-8 字节数加 64 的筛选规则，只适用于固定小样本。尚未确认真实 tokenizer、模板、推理计费、账户可用性和舍入规则。无法接受这一不确定性时，继续只跑本地替身。普通业务必须等可靠上界建立后才可另行设计放行。LOOKUP 只在本机检查，不在首轮请求中。

### 单次 ANALYSIS v2

悉尼时间 2026-12-14 单独授权一次 `glm-ssh-template-v2`。使用首轮同一隔离库和合成证据，未重跑其他场景。当前 ANALYSIS 预留输入 3072、最大输出 768 Token，共 44.8512 Neurons。输入按最终 UTF-8 字节数加 64 进行保守筛选。保持非流式 JSON 对象、关闭额外推理请求、20 秒截止且无重试。实测后该授权已用完。

[GLM 专用模板](../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/GlmAnalysisPrompt.java)把确定性统计和证据局限填入 user 消息中的 template。模型只需补全空串，返回模板对象本身。响应必须含全部 11 个顶层字段，无多余字段。沿用通用业务校验，并限定单条日志引用、四组各一条建议或解释、原样保留局限。拒绝自动补字段或剥离外层包装。普通 Mock 与回环 Chat 仍使用原提示词。

## Stage B 授权清单

- [ ] 负责人确认精确的三个场景、两种模型、数据政策和付费预算 0 USD，接受计量不确定性。另行签发一次性审批 UUID，三个场景共用同一个 UUID。
- [ ] 确认 Workers Free、无付费升级、无自动切换、账户余量足够。为试运行准备独立数据库，三个步骤共用它，禁止重建以绕过预算。
- [ ] 确认版本、报价、命令和本地终端安全。操作员自己注入进程凭据，不通过聊天发送。
- [ ] 每次只运行一个场景。先 BATCH，再 PING，最后 ANALYSIS。逐次核对回执、结算和可用余额，遇到任何异常即停。不得更换审批 ID 重试。
- [ ] 如果需要发送 QA-001 语料、构建真实索引或扩展案例，另行申请授权。

以下为启动示例。本轮三个场景已执行，禁止重放。后续获准运行时在 backend 目录使用已验证的 JAR、同一独立数据库环境和已注入的凭据。APPROVAL_ID 由负责人提供。每次需输入终端显示的确认短语。

```bash
AI_PROVIDER=cloudflare AI_CLOUD_ENABLED=true \
java -Djdk.httpclient.disableRetryConnect=true \
  -jar target/ai-security-log-analyzer-0.1.0-SNAPSHOT.jar \
  --spring.main.web-application-type=none \
  --ai.approval="${APPROVAL_ID:?missing approval}" --ai.smoke=BATCH
```

后续仅在前一步通过并获准时替换最后的场景名称。授权 UUID 用于关联和防重，终端确认属于操作员声明，无法替代外部审批或读取账号套餐。BATCH 只在内存校验向量，不发布或持久化。核对时按 attempt_id 查阅 [数据库说明](DATABASE.md) 的记录，结合终端耗时和平台计量填写[评估模板](evaluation/ai-002d-template.md)。禁止记录原始请求、响应及推理正文。
