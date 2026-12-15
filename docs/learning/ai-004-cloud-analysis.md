# AI-004 · 在告警分析中使用 Workers AI

适用 FR-AI-01～07/09、FR-KB-03、NFR-COST-01、AT-06/07。默认继续使用本地 Mock。业务云端分析按 UTC 日计数，每个项目数据库的管理员和自动策略共享 10 个名额。手动方式最适合首次验证。

## 怎样在 IDEA 操作

1. 升级前备份数据库，停止旧后端。启动新版 SecurityLogAnalyzerApplication 后 Flyway 会应用 V018。仅检查界面时保持默认配置。以管理员身份进入「AI 分析」，选择一条告警即可看见模型和今日额度。
2. 真实发送前确认负责人批准本轮数据、处理范围及用量，核对 Workers Free、账户剩余额度、价格和条款。保持 AI_PROVIDER=mock、AI_CLOUD_ENABLED=false，这两个变量用于历史隔离评估。凭据通过本地忽略的 backend/.env 或进程环境提供，键为 CLOUDFLARE_ACCOUNT_ID、CLOUDFLARE_API_TOKEN。不要将凭据写入共享运行配置。
3. 在 IDEA 的运行配置中添加 VM 选项 `-Djdk.httpclient.disableRetryConnect=true`，监听地址使用 127.0.0.1。以下示例仅开放人工分析合成 Nginx 样本。重启后端使设置生效。

```dotenv
AI_WEB_CLOUDFLARE=true
AI_WEB_PLAN=FREE
AI_WEB_SOURCES=synthetic-nginx-flood
AI_WEB_AUTOMATIC=false
AI_WEB_KNOWLEDGE_SHA256=
```

4. 打开 [AI 分析](http://127.0.0.1:5173/analysis)，选择对应来源，选 Cloudflare · GLM-4.7-Flash，点击「开始分析」或「重新分析」。核对确认框后才提交。详情展示每次调用的回执。来源列表可以逗号分隔，另外支持 public-loghub-openssh 和 public-elastic-nginx，须单独核准。不要把企业日志导入这些来源。来源名称由操作人员管理，不能证明日志出处。
5. 可选知识检索需要单独批准语料。将获准文件在 datasets/knowledge/manifest.json 中的 import_files[].sha256 以逗号分隔填入 AI_WEB_KNOWLEDGE_SHA256。确保对应共享版本已发布，再选择 GLM + BGE-M3。没有合格候选时跳过，避免暗中改用其他模式。
6. 自动云端发送需要另行授权。将 AI_WEB_AUTOMATIC 设为 true，重启后在「配置策略」选择云端模型并启用、确认保存。已保存的云端策略在开关重新打开后可能恢复，建议先停用策略。关闭时先取消策略并保存，再将 AI_WEB_CLOUDFLARE 和 AI_WEB_AUTOMATIC 改为 false 并重启。已送达供应商的请求无法撤回。

## 源码与设计取舍

1. [AnalysisController](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/api/AnalysisController.java) 的 POST /api/v1/alerts/{alertId}/analyses 接受 provider 为 MOCK、CLOUDFLARE、CLOUDFLARE_RAG，缺省 MOCK。沿用 CSRF 和 Idempotency-Key，同键改云端模型或父任务返回 409。GET /api/v1/alerts/{alertId}/cloud-status 仅限 ADMIN。GET /api/v1/analyses/{id} 增加 usage。策略 PATCH /api/v1/analysis-policies/1 通过 provider 固化管理员选择和账号版本。
2. [AnalysisWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java) 按已保存的模型和提示词版本选择路径。保留 AI-003 的过滤、冷却、合并和授权检查。真实任务只允许首次租约出站。进程崩溃可能损失一次机会，换取无自动重发。全局队列仍为单分析槽。
3. [CloudBudget](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/CloudBudget.java) 与 [V018](../../backend/src/main/resources/db/migration/V018__cloud_analysis.sql) 在短事务中用数据库事务锁串行预留，发送前检查策略、管理员版本、来源和有效租约。唯一键约束每任务每用途一次。网络在提交后执行。UTC 日按不同 analysis_id 计数，RAG 的 BGE 和 GLM 各一笔，合计占一个名额。跨日不继续第二笔。Mock 和隔离试验单独计量。
4. [CloudAnalysis](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/CloudAnalysis.java) 仅传规则、窗口长度、计数、采样标记、别名和状态类别。GLM 返回判断，Java 组装事实、局限和引用，再经现有校验器验证。RAG 先做本地混合检索，最多三个候选通过发布、清单类别、哈希、原文切片及敏感信息检查后，各取前 400 个码点，与固定查询一起向量化。一次余弦比较选出一个片段，再检查可见性并最多向 GLM 提供 700 个码点。撤回后隐藏生成内容。临时向量不落库，节省首次全库建索引成本，召回率受本地候选限制。
5. [WebCloud](../../backend/src/main/java/com/aisecurityloganalyzer/evaluation/cloudflare/WebCloud.java) 只使用固定服务地址。每请求按 6,144 输入 Token 预留，以 UTF-8 字节数加 64 筛选，GLM 输出上限 768。沿用项目 2026-12-13 的计价快照，另设本地日/月上限 700 / 21,700 Neurons，2026-12-29 UTC 后停用待复核。估值无法代替精确分词或供应商计费。FREE 是操作人员确认，应用不读取账户套餐，不能保证外部账户零费用。

## 观察与测试

通过 analysis_cloud_call 的 purpose、state、reserved_neurons、input_tokens 和 output_tokens 核对。SETTLED 表示回执可用，业务输出另行校验。BGE 缺少 usage 可在向量有效时继续，缺失的用量保持 UNKNOWN。超时、异常中断保留名额与预留额。EXHAUSTED 或 OVER_LIMIT 暂停当日发送。遇到异常应先停用云端并核对供应商记录。账本只覆盖当前业务库，不含其他应用、独立评估或其他数据库。

- backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 100 项通过。根目录 `python3 backend/scripts/check-core.py` 12 套通过，含 [web-cloud](../../backend/scripts/check-web-cloud.py) 测试专用响应替身。覆盖未授权、超时、同键冲突、最后一个名额竞争、共享限额、BGE 缺回执、知识撤回、Mock 不受限。
- frontend 下 `bun test` 13 项通过，`bun run build` 通过，有大包提示。根目录 `python3 backend/scripts/check-browser.py` 通过 1440 和 390 像素宽度回归，验证默认禁用、额度和角色隔离。
- 上述离线阶段只使用测试库。全库云端索引、批量质量评估与远端 CI 未在本次执行。

### 2026-12-15 单次业务实测

IDEA 启动前还原原库备份预演，再由 Flyway 在原库应用 V018。Spring 按 properties 读取本地配置，WebCloud 只去除凭据外围一对匹配的引号，仍执行原有格式校验。更新后 Maven package 101 项及隔离 web-cloud 套件通过。

经授权，管理员对 synthetic-nginx-flood 的 RULE-HTTP-001 使用 glm-alert-v1，UTC 08:00 窗口内 150 次命中，代表样本 20 条。只发出一笔 GLM 请求，未调用 BGE。页面与账本均显示输入 414、输出 193 Token，状态 SETTLED，业务 SUCCEEDED，耗时 3.63 秒。日计数 1/10，验证后关闭临时云端入口。

模型将规则中危评估为低危，提出扫描或正常批量任务两种可能。全量统计为 114 条 2xx 和 36 条 3xx。模型引用的 E1 说明较笼统，无法单独支撑行为归因。仅确认本次流程和结构校验通过，仍按规则确定优先级。

## 独立练习

为月末 UTC 午夜前开始的 RAG 任务设计测试，模拟第一笔请求已发送、第二笔尚未预留。证明任务不会把第二笔计入错误日期，也不会在恢复时再次发送第一笔。

## 面试问题

- 为什么应用层先读余额再写入可能导致超额？
- 为什么同一任务要分别保留分析名额和两种用途的调用记录？
- 如何区分供应商返回成功、用量可核对和结果可采纳？
- 仅按需重排对成本与召回率分别有什么影响？

建议提交信息 `feat(analysis): add opt-in Workers AI analysis with a shared daily quota`。
