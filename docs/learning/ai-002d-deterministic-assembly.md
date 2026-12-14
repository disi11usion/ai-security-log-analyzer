# AI-002D-E · 让模型判断，让 Java 负责事实

2026-12-14，dev@406634c，关联 FR-AI-03/04/05、NFR-SEC-03、NFR-COST-01、AT-06/07。范围限无知识正文的合成 SSH，普通应用保持 Mock。

## 一、为什么需要两份契约

v2 的返回内容能解析为 JSON，却未通过顶层字段校验。原始正文没有保存，具体原因未知。让模型重复生成窗口统计、局限原文和两组相同别名，会增加输出长度和不一致的机会。

[ModelAssessment](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/ModelAssessment.java) 是模型传输 DTO，只承载一次判断。摘要、威胁类型、严重度、事件别名、证据理由、良性解释、误报条件、调查步骤、缓解建议和假设描述各有独立用途。再合并字段会迫使调用者从自由文本猜测边界。业务对象 [Analysis.Output](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/model/Analysis.java) 仍有 11 个顶层字段，含列表和嵌套事实。旧 API、数据库及前端不需要知道模型契约版本。

## 二、Adapter 和 Validator 分工

[GlmAnalysisPrompt](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/GlmAnalysisPrompt.java) 的固定系统说明给出完整示例，用户 JSON 只放合成证据。JSON Mode 要求生成 JSON 对象，不能保证字段符合约定。JSON Schema 可以描述键、类型与枚举，即使供应商支持也不能证明某个引用确实支持摘要。这里沿用 json_object，未启用未验证的 Schema 能力。

[CompatibleChatModel](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CompatibleChatModel.java) 作为 Adapter 核验模型、终止原因、角色和工具字段，只提取最终内容。[ModelAssessmentValidator](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/ModelAssessmentValidator.java) 拒绝重复键、尾随内容、包装、未知字段、非法类型、空串、非法风险等级和未提供的别名。解析前不补默认值，不从 Markdown 截取子串。差异日志只输出已知缺失键和未知键数量。

## 三、Assembler 如何防止事实漂移

[AnalysisAssembler](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisAssembler.java) 校对快照与上下文中的规则、时间窗、命中数、观察数和样本。命中总数、可读事件数和抽样数可能不同，不能把数组长度同时写入三处。组装器固定 WINDOW 和 UNCONFIRMED，从已核验的引用生成假设别名，复制上下文局限，生成空知识数组。把单条调查建议映射到单元素列表不会改变原意。

[CloudflareChatProbe](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CloudflareChatProbe.java) 将组装结果序列化后重新送入 [AnalysisOutputValidator](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisOutputValidator.java)。重复序列化有开销，但能复用既有严格检查。模型仍可能在描述中编造事实。需要人工判断引用含义、良性解释及建议风险。扩展到 RAG 前必须另行设计多条日志和知识引用的归属验证。

## 四、先结算，再诊断

[ProbeExecutor](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/ProbeExecutor.java) 收到可信用量后先结算。即使后续模型 JSON 失败，实际消耗也保留。无可信回执继续冻结。[ChatCapture](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/ChatCapture.java) 在结果处理后独立尝试保存。故障不会退费或重发。原文可能含敏感内容，默认关闭。

[ChatReplay](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/ChatReplay.java) 是独立只读入口。按元数据选择旧版或新版解析路径，重新从 response.json 解析。跨版诊断不能把旧实验标成通过。具体命令、路径、权限和 7 天人工清理见[操作说明](../AI-002D-CLOUDFLARE.md)。仅允许人工脱敏并批准后把必要样本转换成测试替身。

## 五、如何评价可靠性与成本

[模型测试](../../backend/src/test/java/com/aisecurityloganalyzer/analysis/application/ModelAssessmentTest.java) 覆盖十字段、反例、事实组装和完整业务对象。[保存测试](../../backend/src/test/java/com/aisecurityloganalyzer/evaluation/cloudflare/ChatCaptureTest.java) 检查权限、凭据、越界、损坏和历史回放。[集成检查](../../backend/src/test/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareChecks.java) 使用本机 HTTP、独立进程和临时 PostgreSQL 检查已结算但业务失败、拒绝重放、写入故障及账本不变。

本地 Maven verify 53 项通过，四套集成和 Cloudflare 专项通过，前端 4 项及构建通过。请求 1458 字节加 64 小于 2048。按原费率预留 2048 × 0.0055 + 640 × 0.0364 = 34.56 Neurons。字节量、预留和真实用量分开记录。[一次真实 v3 请求](../evaluation/ai-002d-stage-b.md)使用输入 273、输出 113 Token，耗时 2.153 秒，账本估算 5.6147 Neurons。断开数据库并清空凭据环境后用同版本回放，仍通过全部结构校验。回放属于同一份证据，不能重复计入样本量。后续分别统计模型结构通过率、组装通过率、业务通过率和人工认可率。每次有效分析消耗按全部尝试的总消耗除以人工认可的次数，分母为零时不可计算。

## Stage C · 用少量请求检查判断质量

1. [Scenario](../../backend/src/main/java/com/aisecurityloganalyzer/model/cloudflare/Scenario.java) 用枚举固定六个窗口。v3 后缀用来选择原始证据范围。回放 C4 时只能引用 E1 至 E5，即使总数为 20，也不能接受 E20。
2. [CloudflareLedger](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudflareLedger.java) 把所有案例映射到同一 ANALYSIS 用途，继续利用数据库唯一约束防止换案例重复使用审批。版本只负责区分样本与核对结算。
3. [SshReview](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/SshReview.java) 在验证后提取固定信号，不保留自由文本。代价是无法判断否定语境。例如“无法确认成功”也包含“成功”。命中只提示复核。
4. [本轮结果](../evaluation/ai-002d-stage-c.md)中，C2 和 C3 只改变窗口，C2 和 C4 只改变样本数。三次等级分别为 MEDIUM、LOW、HIGH。每组各一次无法隔离生成随机性，后续应保持规则优先级独立。六例结构都通过，平均每次结构通过消耗 5.9194 Neurons，人工认可率未知。

Stage C 本地 Maven verify 54 项、四套集成和 Cloudflare 专项通过。新增断言逐例比对整个用户 JSON 和序列化长度，检查同一审批不可跨案例使用。复用 C1 后新增五次，平台统计 29.9017 Neurons。后五例未保存原文，真实回放只覆盖 C1，其余用本机替身验证回放路径。

**练习**。离线分别写出一条肯定句和一条否定句，使两者触发相同的 successPhrase，再解释为什么不能把该标记计为入侵成功断言率。

建议提交信息为 `feat(ai): evaluate six synthetic SSH cases with scoped replay and usage checks`。

## 独立练习

在本机替身构造命中 12 次、可读事件 9 条、样本 5 条的快照，分别断言三个计数字段。再用未提供的 E9 替换一个合法引用，验证它在模型校验阶段被拒绝且不会再次发送。

## 面试自测

1. 为什么选择一个证据别名交给模型，而窗口统计交给 Java？
2. 严格 JSON Schema 能解决哪些问题，哪些仍需业务校验？
3. 如何区分成功扣量、生成失败和文件写入失败？
4. 如何验证离线回放无法启动真实调用或更改账本？
5. 为什么同一个旧响应通过新版解析也不能算作新版实测？

建议提交信息为 `feat(ai): separate model assessment from deterministic analysis and add local response replay`。
