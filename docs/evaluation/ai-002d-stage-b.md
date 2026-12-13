# AI-002D · Stage B 首次真实验证

2026-12-13 UTC，状态 **IN PROGRESS**。按[试运行清单](../AI-002D-CLOUDFLARE.md)完成三次请求，未重试。首个请求缺少用量，暂停并对账后获准继续。PING 通过，ANALYSIS 未通过业务校验。未开展质量评估。

## 范围与环境

- 负责人在本次会话授权最小真实验证并要求控制用量。操作员为本轮生成关联 ID `02b260e8-6b58-4238-8afc-ad463a03b2d3`。没有扩大授权到业务流量、付费服务、真实日志、QA-001、索引或批量评估。
- 基于 `dev@72a2d27` 及本地变更。首次 BATCH 仅增加 Receipt 结构诊断，后续 GLM 使用回执兼容和推理参数变更后的 JAR。使用隔离的非 Web JAR、独立 PostgreSQL 账本和未激活的向量空间。凭据从本机忽略文件注入子进程环境。保留本地账本，数据库已停止。普通服务和 CI 没有启用真实调用。
- 采用负责人指定的 Workers Free 策略，付费预算 0 USD。连接无账单读取权限，未独立核实套餐或账单。10:24 UTC 调用前按平台当日用量计，已有 2 次，约 17.3143 Neurons。[官方费率](https://developers.cloudflare.com/workers-ai/platform/pricing/)快照为 `workers-ai-2026-12-13`，每日免费额度 10,000 Neurons。

## 请求与回执

| 场景 | HTTP 与耗时 | 模型与响应 | 账本 |
|---|---|---|---|
| BATCH | 200，596 ms | `@cf/baai/bge-m3` 回显匹配，修订未锁定。两条结果均有 index，embedding 长度各为 1024。未获得可用的 usage 对象 | UNKNOWN / INVALID_RECEIPT，已单独对账，pending_review 为假 |
| PING | 200，1038 ms | GLM-4.7-Flash，单条 assistant，stop，最小 JSON 符合预期 | SETTLED / VALID |
| ANALYSIS | 200，16510 ms | GLM-4.7-Flash，单条 assistant，stop，内容未通过业务校验 | SETTLED / INVALID |

BATCH 的 attempt 为 `5cdf4c2d-fdd0-4f51-86e5-09031c9f708a`，10:24:19 UTC。通过 `POST /ai/v1/embeddings` 一次发送两条固定合成短文本，预处理版本 `synthetic-raw-v1`，无 Chat Prompt。耗时包含准备、传输和回执处理。回执解析先于业务校验，未确认 index 唯一性、向量有限性或非零范数，未保存或发布向量。没有记录原始响应。

## 计量核对

| 证据 | 输入 / 输出 Token | Neurons |
|---|---|---:|
| 本地预留 | 256 / 0 | 0.275200 |
| API 回执 | 未知 | 未知 |
| Workers AI Analytics 同秒同模型，1 次 | 20 / 0 | 0.021491759 |
| 按平台输入量和快照反算 | 20 / 0 | 0.021500000 |

10:26 UTC 再查 Cloudflare GraphQL `aiInferenceAdaptiveGroups`，按 UTC 当日、datetime 和 modelId 分组。10:24:19 只有一条 BGE-M3 调用。该模型当天从 1 次增至 2 次，输入从 16 增至 36，Neurons 从 0.017193407 增至 0.038685166。GLM 仍为 1 次，来自本轮之前。账户当日合计约 17.3358 Neurons。快照反算比平台多 0.000008241 Neurons。平台汇总有延迟，空结果不能记零。

负责人确认继续后，10:31:12 UTC 在原隔离数据库向 cloudflare_reconciliation 追加一条复核，evidence_id 为 `61a3ff22-a24d-40db-809a-0b906634bb80`，确认 0.021491759 Neurons。依据为同秒同模型唯一调用、前后计数和消耗增量相符。平台统计未按 attempt ID 关联，不能证明实际账单金额。依照[数据库说明](../DATABASE.md)保留原 UNKNOWN / INVALID_RECEIPT、历史预留和空 Token，复查 pending_review 为假。未重放 BATCH。

## GLM-4.7-Flash

经 `POST /ai/v1/chat/completions` 调用 `@cf/zai-org/glm-4.7-flash`，模型回显匹配，修订未锁定。非流式、json_object，提交 `chat_template_kwargs.enable_thinking=false`，最大输出分别为 128、2000。仅发送固定 PING 和 5 条合成 SSH 事件，不含知识库正文。两次都有 prompt_tokens、completion_tokens、total_tokens，均无非空推理正文，未单列推理 Token，无法证明推理是否完全计入输出上限。

- 10:32:21 UTC，PING，`ping-v1`，attempt `3c727205-a4b6-4b5f-bb77-6ea15d49d122`。
- 10:32:47 UTC，ANALYSIS，`chat-evidence-v1`，attempt `a11ecac8-3b6f-4600-ad7a-10fc3a8fc7ef`。收到最终内容，工具、拒答、输出截断标志均未触发。失败在 VALIDATION 阶段，未保存响应，无法确定是 JSON、结构、引用、事实或其他校验失败。实测后才添加的错误分类不能回溯本次原因。不得自动改写、采纳或重试。

| 场景 | 输入 / 输出 Token | 预留 Neurons | 回执按单价估算 | 平台 Neurons |
|---|---:|---:|---:|---:|
| PING | 22 / 6 | 7.4752 | 0.3394 | 0.3393999934 |
| ANALYSIS | 329 / 569 | 95.3280 | 22.5211 | 22.5211009979 |
| 两次合计 | 351 / 575 | 102.8032 | 22.8605 | 22.8605009913 |

10:35 UTC 复查 Analytics，10:32:22 和 10:33:04 各一条 GLM 记录，输入、输出均与回执相符。两次合计比估算多约 0.000001 Neurons。含 BATCH 的三次最小验证共约 22.8820 Neurons。账户含此前两次其他调用，当日共约 40.1963 Neurons。平台汇总有延迟，不代表实际账单。未申请新权限，未升级套餐。复查三条账本记录均无需进一步核账。

## 本地回归

在 backend 执行 `./mvnw -o -B -ntp -Pcoverage verify` 通过 40 项单测。根目录执行 `python3 backend/scripts/check-core.py` 通过四套集成及 Cloudflare 专项。新增用例模拟缺失 usage、错误回执、向量重复 index、复核前阻断、复核后原场景不可重放、GLM 禁用额外推理参数、空与非空工具列表及分析拒绝分类。仅本地替身验证了修复后的向量校验流程。自审完成，未作独立评审或远端 CI。后续优先离线改进提示词与输出契约，需另行授权才能再调用模型。

## 2026-12-14 悉尼时间 · GLM v2 单次验证

负责人另行授权在离线通过后验证一次新版分析。基于 `dev@72a2d27` 及本地 Stage B 改动，仍使用原隔离账本。授权关联 ID 为 `393f788e-559a-49ea-b999-5034c03cc1f7`，仅用于一次 v2 ANALYSIS。未重放旧提示词，未调用 BATCH 或 PING。

### 先离线验证

- `(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)` 42 项通过。覆盖模板补全、未填字符串、字段扩展、局限篡改、事实和引用伪造、别名不一致，以及拒绝引入知识正文。
- `python3 backend/scripts/check-core.py` 四套集成通过，21.6 秒。Cloudflare 本机 HTTP 和 PostgreSQL 专项通过，验证模板结构、768 Token 上限、新版账本标记、同审批防重放和两进程竞争一份分析额度。
- 同一 UTC 账期，调用前 Analytics 约 40.1963 Neurons。按[官方计价表](https://developers.cloudflare.com/workers-ai/platform/pricing/)核对输入和输出费率。沿用负责人指定的 Free 策略，未更改套餐，账单权限仍不可用。

### 真实结果

`@cf/zai-org/glm-4.7-flash`，`glm-ssh-template-v2`，attempt `54ac0a61-647c-48d0-a4c6-3d5282e5c3e0`。悉尼 01:05:04 开始，对应 2026-12-13 14:05:04 UTC。固定 5 条合成 SSH 事件，无知识片段。沿用非流式 json_object 和关闭额外推理请求。无重试，无模型切换。

| 指标 | v1 首次分析 | v2 单次分析 |
|---|---:|---:|
| 预留输入 / 输出 Token | 4096 / 2000 | 3072 / 768 |
| 预留 Neurons | 95.3280 | 44.8512 |
| 回执输入 / 输出 Token | 329 / 569 | 385 / 400 |
| 按回执估算 Neurons | 22.5211 | 16.6775 |
| 耗时 | 16.510 秒 | 11.579 秒 |
| 业务校验 | 未通过，原因分类未知 | 未通过，FIELDS |

HTTP 200，模型 ID 匹配，单条 assistant，finish_reason 为 stop。内容非空，未见非空推理正文、工具调用或拒答，未单列推理 Token。账本 SETTLED / TOKEN_RECEIPT，业务 INVALID，无待复核项。模型内容可解析为 JSON，顶层未满足 11 个规定字段的对象契约。后续证据和事实检查没有执行。未保存原始响应，无法确定缺少、多出哪些键，或是否存在额外包装层。没有自动补字段、放宽规则或发布结果。

14:07 UTC 只读核对 Workers AI Analytics，14:05:16 同模型仅一条记录，输入 385、输出 400 Token，平台计量 16.6774997711 Neurons，和回执估算相符。账户当日累计约 56.8738 Neurons。两次分析的样本消耗相差约 25.95%，两次都未通过业务校验，不能据此估算每次有效分析的成本。

### 失败后的离线定位

新增 FieldMismatch 诊断，区分非对象、单个 template 包装、本地契约中的缺失键及额外键数量。未知键名和正文均不输出。测试覆盖包装、数组、缺失、附加私密字段等合成样本。相同命令复跑通过 43 个单测、四套集成（22.0 秒）及 Cloudflare 专项。未再次发起推理。一次样本不足以推断稳定性或平均成本。

## AI-002D-E · v3 单次试运行

2026-12-14，基于 dev@406634c。使用 Stage A 离线验证通过的本地 JAR。原 v1/v2 的模型响应无法恢复，旧结果如上保留。

- 场景为原五分钟五条合成 SSH 登录失败，发送规则码、窗口、观察数、事件别名和固定中文系统说明。无日志正文或知识片段。
- `glm-ssh-assessment-v3`，十个扁平字段，Java 构造确定性字段后再执行 11 字段业务校验。HTTP 200 不能代替任一校验。
- 序列化请求 1458 字节，示例 469 字节。输入预留 2048 Token、最大输出 640 Token、预留 34.56 Neurons。实测结果如下。
- 负责人已另行授权在原账本上请求一次 GLM 并本地保存。按[受控流程](../AI-002D-CLOUDFLARE.md)保存响应，记录 attempt、HTTP、回执、平台用量、耗时、模型契约、组装和最终校验结果。失败优先离线回放，禁止自动追加请求。

### 单次真实结果与回放

悉尼时间 2026-12-14 01:39:55 开始，对应 2026-12-13 14:39:55 UTC。授权关联 ID `7591d66f-5602-43b2-b16d-d94f3f3fba59`，attempt `9d5f9e0a-a9f1-4ecb-a823-64d4738986b0`。仅一次 GLM-4.7-Flash 请求，未重试。

| 证据 | 结果 |
|---|---|
| HTTP 与时限 | 200，stop，应用测得 2153 ms |
| Token 回执 | 输入 273，输出 113，合计 386。未单列推理 Token，不能按零推断 |
| 预留与估算 | 预留 34.56 Neurons，按回执估算 5.6147 Neurons |
| 校验 | 模型十字段通过，Java 组装通过，最终 11 字段业务校验通过，无失败代码 |
| 账本 | SETTLED / TOKEN_RECEIPT / VALID，不需复核 |
| 离线回放 | 停止隔离库后，从空环境仅传入 PATH 和 HOME，按原版本运行 ChatReplay，ORIGINAL / VALID，未重复请求或计费 |

私有目录 `backend/data-local/ai002d-stageb/.local/ai-debug/cloudflare/9d5f9e0a-a9f1-4ecb-a823-64d4738986b0/` 权限 0700。response.json、content.txt、metadata.json 均为 0600、非符号链接且被 Git 忽略。已核对最终内容与响应一致，元数据与账本标识一致。建议 2026-12-21 前经授权人工清理，无自动删除。未在文档包含原始响应或转作测试素材。仅确认固定场景的结构和业务约束，未进行人工语义评审。

14:41 UTC 只读复核 Workers AI Analytics，14:39:57 同模型恰有一条新增记录，273 输入、113 输出 Token，5.6147003174 Neurons，与本地按回执估算一致到四位小数。该 UTC 日账户累计约 62.4885 Neurons。平台用量不等于已核实的账单金额，本次没有读取账单。当前单次消耗较 v2 低 66.3%，不能由此推断长期平均降幅。后续[六例质量评估计划](../plans/AI-002-Real-LLM-Integration.md)尚未获准执行。
