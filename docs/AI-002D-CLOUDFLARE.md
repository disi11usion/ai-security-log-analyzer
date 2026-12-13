# AI-002D · Cloudflare 配置、计量与最小授权

2026-12-13 复核。负责人已选择 Workers AI Free，未授权发送任何数据。默认 Mock、本机回环替身和单独的人工评估是三个入口。Web 应用没有真实发送路径。无需 Worker、Gateway、Vectorize、D1、AI Search 或额外付费服务。

## 支持证据

| 核对项 | 官方记录 | 本地契约与待验项 |
|---|---|---|
| 鉴权及路径 | [REST 认证](https://developers.cloudflare.com/workers-ai/get-started/rest-api/) 和 [OpenAI 兼容接口](https://developers.cloudflare.com/workers-ai/configuration/open-ai-compatibility/) | 固定 HTTPS、账号路径、Bearer 和两个 POST 路径。替身无凭据。账号权限和模型可达性尚未验证 |
| 向量 | [Cloudflare BGE-M3](https://developers.cloudflare.com/workers-ai/models/bge-m3/) 标注 60,000 上下文。[BAAI 模型卡](https://huggingface.co/BAAI/bge-m3) 列出 1024 维、8192 长度 | 不将上下文等同单文本或批量配额。试运行固定两条短文本。要求精确模型 ID、OpenAI data 数组、唯一 index、1024 维有限非零向量和 usage。兼容端点的实际维度、批量限制与 model 回显待实测 |
| 对话 | [GLM-4.7-Flash](https://developers.cloudflare.com/workers-ai/models/glm-4.7-flash/) 标注 131,072 上下文、推理、max_completion_tokens、response_format、choices 和 usage | 非流式，单条 assistant，finish_reason 必须为 stop。仅读取最终 content，不记录 reasoning_content。拒绝工具和函数调用。推理开销是否完全包含在输出上限仍待验证 |
| 结构化结果 | [JSON Mode](https://developers.cloudflare.com/workers-ai/features/json-mode/) 的模型清单没有列出此 GLM | json_object 是待验证的请求。未启用 JSON Schema。若拒绝则停止，另行评估纯提示词 JSON，不自动降级或切换模型。所有分析保留别名、观察事实、证据及引用校验 |
| 数据 | [Workers AI 数据政策](https://developers.cloudflare.com/workers-ai/platform/data-usage/) | 标准无状态推理按处理需要使用内容，不用于训练。存在例外和操作元数据保留，不能推断所有数据均不留存。只允许本页列出的合成文本，不发实际日志、知识库、用户、IP、路径或密钥正文 |
| 错误 | [错误表](https://developers.cloudflare.com/workers-ai/platform/errors/) | 429 中 3036 表示免费额度耗尽，3040 表示暂时容量不足，其他限流单列。所有错误均停止，不重试，不购买额度。即使已人工对账，3036 当日仍阻止发送 |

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

| 场景 | 固定内容 | 预留输入 / 输出 Token | 预留 Neurons |
|---|---|---:|---:|
| BATCH | Synthetic SSH login failure. 和 Synthetic HTTP status 404. | 256 / 0 | 0.2752 |
| PING | 固定指令要求仅返回 ok 为 true 的 JSON 对象，用户输入为 {"test":1} | 512 / 128 | 7.4752 |
| ANALYSIS | 固定系统提示词、合成 SSH 规则、5 分钟 5 次、E1–E5、空知识、证据局限 | 4096 / 2000 | 95.3280 |
| 总计 | 最多三次 HTTP，无重试 | 4864 / 2128 | 103.0784 |

**103.0784 是计划预留量，不能作为供应商保证的最大用量。** 等值约 0.001134 USD。请求校验使用最终 UTF-8 字节数加 64 的筛选规则，只适用于固定小样本。尚未确认真实 tokenizer、模板、推理计费、账户可用性和舍入规则。无法接受这一不确定性时，继续只跑本地替身。普通业务必须等可靠上界建立后才可另行设计放行。LOOKUP 只在本机检查，不在首轮请求中。

## Stage B 授权清单

- [ ] 负责人确认精确的三个场景、两种模型、数据政策和付费预算 0 USD，接受计量不确定性。另行签发一次性审批 UUID，三个场景共用同一个 UUID。
- [ ] 确认 Workers Free、无付费升级、无自动切换、账户余量足够。为试运行准备独立数据库，三个步骤共用它，禁止重建以绕过预算。
- [ ] 确认版本、报价、命令和本地终端安全。操作员自己注入进程凭据，不通过聊天发送。
- [ ] 每次只运行一个场景。先 BATCH，再 PING，最后 ANALYSIS。逐次核对回执、结算和可用余额，遇到任何异常即停。不得更换审批 ID 重试。
- [ ] 如果需要发送 QA-001 语料、构建真实索引或扩展案例，另行申请授权。

尚未执行以下指令。授权后在 backend 目录使用已验证的 JAR、独立数据库环境和已注入的凭据。APPROVAL_ID 由负责人提供。每次需输入终端显示的确认短语。

```bash
AI_PROVIDER=cloudflare AI_CLOUD_ENABLED=true \
java -Djdk.httpclient.disableRetryConnect=true \
  -jar target/ai-security-log-analyzer-0.1.0-SNAPSHOT.jar \
  --spring.main.web-application-type=none \
  --ai.approval="${APPROVAL_ID:?missing approval}" --ai.smoke=BATCH
```

后续仅在前一步通过并获准时替换最后的场景名称。授权 UUID 用于关联和防重，终端确认属于操作员声明，无法替代外部审批或读取账号套餐。BATCH 只在内存校验向量，不发布或持久化。核对时按 attempt_id 查阅 [数据库说明](DATABASE.md) 的记录，结合终端耗时和平台计量填写[评估模板](evaluation/ai-002d-template.md)。禁止记录原始请求、响应及推理正文。
