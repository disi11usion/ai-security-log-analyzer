# AI-001 学习笔记 · 告警证据与 Mock RAG 分析

## 一次分析如何完成

1. [AnalysisController](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/api/AnalysisController.java) 接收授权用户的请求，使用 UUID 请求键向数据库登记任务，返回 HTTP 202 与结果地址。
2. [AnalysisEvidenceBuilder](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisEvidenceBuilder.java) 复用告警证据的固定窗口与规则谓词，在一次 `REPEATABLE_READ` 查询中冻结窗口、实际命中数和前 20 条证据。以后窗口再收到日志，已建任务仍使用最初的快照。
3. [AnalysisWorker](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisWorker.java) 认领任务并复核账号权限。它根据固定规则和有限状态类别选择查询词，通过 Java 接口从已发布共享知识中取最多 5 个候选块，并按来源去重。
4. [AnalysisModel](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisModel.java) 接收规则、计数、状态类别以及本次别名。Mock 根据这些字段生成模板化分析，知识的类别与别名决定引用和提示。保留真实 IDs 的快照和交给模型的投影属于两个边界。日志与知识正文无需进入当前 Mock。
5. [AnalysisOutputValidator](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisOutputValidator.java) 校验 JSON、字段、类型和长度，确认 `E1`、`K1` 等别名确实属于本次上下文。持久化结果通过服务器引用映射恢复 UUID。离线验证不需要云端账号。

## 幂等、租约和证据版本

同一个告警、请求者和请求键在 [V008](../../backend/src/main/resources/db/migration/V008__mock_alert_analysis.sql) 中有唯一约束。重复提交返回原任务，因此前端遇到网络故障可以沿用原键。重新分析使用新键，历史保留先前快照和结果。快照 SHA-256 用于判断证据版本是否相同，两个独立请求可以得到相同证据指纹。

[领取 SQL](../../backend/src/main/resources/sql/analysis/claim.sql) 用 `FOR UPDATE SKIP LOCKED` 让多个工作器跳过其他工作器锁定的行。领取后即提交，调用知识检索时不保留队列锁。进程崩溃后其他实例可以在租约过期时重新领取。终态更新核对租约 ID，防止旧工作器晚到结果覆盖数据。

## 引用与信任边界

历史中保留文档、版本、分块、构建与码点区间。撤回以后，关联别名可显示为已失效，对应来源 ID 及区间不再在详情中公开。别名核验保证引用来自输入，仍需人工判断它是否支持风险判断。Mock 的评估和规则严重度分开，重复 SSH 失败也可能来自过期凭据。

真实模型可能输出伪造引用、超长正文或未知字段，因此结构化 JSON、约束检查与服务端引用映射是不同的校验层。真实云端模型还需依据 ADR-004 验证模型供应商、授权、脱敏后的实际请求与预算，当前 Mock 的验收无法覆盖这些环节。

## 本地练习

启动新版本后端，让 Flyway 应用 V008。在告警工作台导入 SSH 示例，点击「查看证据」和「开始 Mock 分析」。对照日志证据列表核验引用 UUID。给共享知识文件构建索引后重新分析，比较历史证据指纹和知识引用。把该文档撤回，再打开分析历史查看引用状态。

用 `./mvnw package` 验证构建；用隔离库运行 `backend/scripts/check-mock-analysis.py` 复现幂等、授权、引用和恢复。操作说明及实测见[进度记录](../PROGRESS.md)。

## 复习题

1. 为什么请求幂等键和证据内容的 SHA-256 应分开保存？
2. 一次只送前 20 条日志时，为什么还要保存完整命中数？
3. 遇到两次相同的超时重试，数据库如何防止两条等价任务同时写成功？
4. 旧报告引用的知识后来被撤回，为什么数据库仍需保留原引用关系？
