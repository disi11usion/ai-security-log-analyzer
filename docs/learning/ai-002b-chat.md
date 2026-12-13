# AI-002B · 让 Chat 只接收经过筛选的证据

2026-12-13，基于 `dev@3a9941c` 和本地 AI-002A。对应 FR-AI-02～07、AT-06/07 的本地部分。目标是用真实 HTTP 边界验证输入、输出和失败处理。保留原有手动异步分析、九条迁移和默认 Mock，未开启云端或自动分析。

## 一次分析的五个检查点

1. **选择模型与版本。** [AnalysisModelConfiguration](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisModelConfiguration.java) 在端口为 0 时创建原有 mock-rag-v2。隔离测试进程指定 `analysis.chat.fixture-port` 后使用 loopback-chat-v1 和 chat-evidence-v1。AnalysisService 入队保存两个版本，AnalysisWorker 领取时逐一比对，版本不符跳过。更改提示词须同步更新版本。
2. **确定可见证据。** 复用 AnalysisContextBuilder，对照活动空间、发布索引和共享权限筛选知识。最多 5 段、单段 700 码点、合计 2500 码点。模型只接收规则编号、观察计数、窗口分钟、抽样标记、事件别名和状态类别、知识别名与类别及过滤后的正文、局限说明。日志 ID、原始请求、地址、文档标题和内部引用映射留在服务端。
3. **分离指令与数据。** [ChatAnalysisModel](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/ChatAnalysisModel.java) 将固定 SystemMessage 与 JSON UserMessage 分开。知识里的角色标记不会变成新消息。要求给出替代解释、误报考量、调查建议及未确认假设。过滤命中凭据、邮件、地址等模式的整行，有漏检和误删风险。只验证合成样例，不能单靠提示词或正则保证安全。
4. **分层校验。** [CompatibleChatModel](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CompatibleChatModel.java)（AI-002D 前名为 FixtureChatModel） 实现 Spring AI ChatModel。与 BGE-M3 共用 [LoopbackFixture](../../backend/src/main/java/com/aisecurityloganalyzer/common/LoopbackFixture.java)，固定回环地址，关闭代理和跳转，无密钥、无工具。POST /v1/chat/completions 只接受单条正常结束的 assistant 消息。外层拒绝工具调用、重复字段、截断和错误模型。内层复用 AnalysisOutputValidator 验证 JSON 字段、数值与快照一致、引用属于本次输入、假设为 UNCONFIRMED。结构校验无法证明自由文本全部符合事实。
5. **撤回后复核。** [AnalysisService](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisService.java) 读取 Chat 历史时检查全部上下文。即使未显式引用，模型仍可能复述知识。任一片段失效时保留任务状态和日志证据，返回 result=null 和失效别名，[前端](../../frontend/src/features/analysis/AlertAnalysis.tsx) 提示重新分析。代价是同时隐藏仍然有效的生成内容。数据库原记录保留供审计，旧 Mock 仍按原行为过滤引用。已下发的页面需重新查询才能反映撤回。

## 测试与复现

从仓库根目录执行，离线构建需已有依赖缓存。

```sh
(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)
python3 backend/scripts/quality-report.py
python3 backend/scripts/check-core.py
(cd frontend && bun run build)
```

- [ChatAnalysisModelTest](../../backend/src/test/java/com/aisecurityloganalyzer/analysis/application/ChatAnalysisModelTest.java) 覆盖字段隔离、敏感样例、错误响应及默认配置。JUnit 28 项通过，0 跳过。全后端单测行 519/1694（30.64%），分支 286/815（35.09%）。
- [chat_fixture.py](../../backend/scripts/chat_fixture.py) 在 HTTP 接收端检查消息角色、白名单、恶意文本和敏感样例。与 [check-mock-analysis.py](../../backend/scripts/check-mock-analysis.py) 联合验证仅证据、共享知识、权限、撤回和缺少 claims/context 的旧记录。合成窗口命中数 25～28 分别触发伪引用、篡改计数、工具调用和非法 JSON，均 FAILED / INVALID_MODEL_OUTPUT。29 触发 429，记录 ANALYSIS_FAILED，告警仍可查。
- 四套本地隔离测试通过，每库九条迁移。复跑确认未显式引用的失效上下文同样触发隐藏，旧提示词的待处理任务以 CONFIG_VERSION_UNAVAILABLE 跳过。TypeScript 和 Vite 通过，主包 763.79 kB 警告保留。无数据库迁移、外部依赖或真实模型费用。

## 局限与下一步

连接和单次读取超时分别为 1 秒和 3 秒，Chat 响应上限 128 KiB。记录任务状态和受控原因，不保存原始 HTTP 响应和异常正文。尚无总时限、独立调用耗时指标、Token 计量、预算账本和 429 分类。AI-002C 继续处理出站授权与并发预算。未执行真实云端、浏览器联调、性能测量或本次远端 CI。仅自审，待独立评审和人工确认。

## 独立练习

扩展替身，让一次返回两个候选回答。在脚本中断言任务失败、没有结果落库，下一次正常分析仍能完成。

## 面试问题

1. 为什么模型版本和提示词版本需要分别保存？
2. 固定系统消息与 JSON 用户消息分别解决什么问题，还留下哪些注入风险？
3. 如何区分引用存在、引用可见和引用真正支持结论？
4. 为什么知识撤回后只删除引用仍可能泄露正文？

建议提交 `feat(analysis): validate versioned chat analysis against a loopback model`。
