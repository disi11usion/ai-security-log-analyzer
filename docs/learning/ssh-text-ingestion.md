# 学习笔记 · SSH 认证日志文本导入

## 先动手

启动后端和前端，打开告警工作台。展开“导入 SSH 文本日志”，点击“填入合成样本”，再点击“导入文本”。使用一个此前没有导入过的来源名，这样可以从零观察结果。[本地运行说明](../../README.md#本地运行)

样本有 7 条非空行。应看到 6 条入库、1 条拒绝。入库的 6 条包含 5 次失败和 1 次成功。打开新告警，证据面板会显示 5 条失败事件。第 7 行的错误消息给出拒绝原因，便于定位输入。

## 1. 文本怎样变成事件

| 输入片段 | 解析后 | 用途 |
|---|---|---|
| `Dec  8 18:00:00`，导入年份 `2026`，时区 `Australia/Sydney` | `2026-12-08T07:00:00Z` | 在 UTC 上确定检测窗口 |
| `Failed password` / `Accepted publickey` | `AUTH_FAILURE` / `AUTH_SUCCESS` | 分辨失败和成功 |
| `from 192.0.2.45` | 源 IP | 和来源一起作为告警分组键 |
| 表单中的来源 | `sourceKey` | 区分不同服务器或数据批次的逻辑来源 |

传统 syslog 的时间戳缺少年份和时区，导入时必须补充。ISO 8601 时间戳自带 UTC 偏移，可以直接换算。遇到夏令时切换，某个本地时间可能出现两次，也可能不存在。解析器要求它只对应一个偏移，否则将该行列为错误。使用带偏移的时间戳可以明确是哪一次。[RFC 3164 时间戳格式](https://www.rfc-editor.org/rfc/rfc3164.html#section-4.1.2)

解析器只接收本次支持的 OpenSSH `sshd` 认证结果行，并检查时间、IPv4 或 IPv6 和源端口。用户名、主机名、指纹和原文不写入数据库，当前只保存检测和证据查询所需的标准化字段。[OpenSSH 日志生成代码](https://github.com/openssh/openssh-portable/blob/master/auth.c)

## 2. 坏行、事务和计数

控制器先限制请求为 UTF-8、最多 64 KiB 和 100 行，再逐行解析。空行不计入总数，错误用原文本的行号表示。解析结果分成合法事件和行错误，后续只有合法事件进入数据库事务。

小批量导入与告警更新使用同一事务。坏行在解析阶段已经排除，因此它不会阻止其他合法行入库。遇到数据库故障时，合法事件和告警更新一起回滚。两类错误需要区别处理，否则页面可能把数据库写入失败误报为解析失败。

## 3. 规则为何只有五条证据

规则从数据库筛选同一来源、同一 IP、同一固定 UTC 窗口内的 `AUTH_FAILURE` 事件。窗口采用左闭右开区间，例如 `[07:00, 07:05)`。刚好在 `07:05:00Z` 的失败归下一窗口。认证成功仍可入库，证据查询也只返回失败事件。

现有 JSON 演示样本有外部事件 ID，可以按来源和 ID 去重。原始文本行没有稳定事件 ID。两条日志即使在同一秒、文本相同，也可能是两个真实事件，因此本切片保留两条记录。重复导入同一段文本会再次入库。同一个来源、IP 和窗口仍只有一条告警，命中计数会增加。

## 读代码的顺序

1. [TextImportController.java](../../backend/src/main/java/com/aisecurityloganalyzer/demo/api/TextImportController.java) 负责读入、限额、逐行处理和反馈。
2. [SshTextParser.java](../../backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/SshTextParser.java) 将一行文本转换成标准化事件，不访问数据库。
3. [DemoIngestionService.java](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 在一个事务中写入有效事件、计算窗口并更新告警。
4. [SshTextImport.tsx](../../frontend/src/features/ingestion/SshTextImport.tsx) 提交文本、展示错误，并在导入成功时刷新告警列表。

对应 SRS 为 FR-LOG-02 的合成文本入口、FR-LOG-03 的 SSH 解析、FR-LOG-04 的时间标准化、FR-LOG-05 的批次反馈，以及 FR-DET-02/03 的窗口和证据。受保护的正式上传、其他日志类型和原文留存仍是后续功能。[需求规格](../REQUIREMENTS.md)

## 复习练习

1. 先导入 4 条失败和 1 条成功，再单独导入第 5 条失败。在哪一步出现告警，为什么？
2. 把第 5 条失败移到下一窗口的第一秒。两个窗口各计几条？
3. 对照传统 syslog 和带偏移的 ISO 时间。为什么不能用开发机器的时区替代日志来源时区？
4. 把一行的 IP 换成 `999.0.0.1`。为什么该行会显示拒绝，其他合法行仍能入库？

在一个空的测试库上，可以运行 `python3 backend/scripts/check-ssh-text.py` 复验这些边界。建议先自己推导，再对照 [HTTP 回归脚本](../../backend/scripts/check-ssh-text.py)。
