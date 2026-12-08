# LOG-002 学习笔记 · 从 Nginx Combined 到安全事件

## 从日志行提取需要的字段

Combined 格式把源地址、用户、时间、带引号的请求行、响应状态和 Referer/User-Agent 放在固定位置。请求行由方法、目标和协议版本组成。解析器按字段边界匹配，使用现有 IP 字面量校验，避免 DNS 查询。时间例如 `08/Dec/2026:18:01:59 +1100`，用英文月份和显式偏移解析，转换为 `2026-12-08T07:01:59Z`。非法日期、IP、状态和目标返回固定原因。默认 Combined 会转义字段内的引号，原始自定义 `log_format` 和其他转义模式不在本切片范围。[解析器](../../backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/NginxCombinedParser.java) · [Nginx 官方格式说明](https://nginx.org/en/docs/http/ngx_http_log_module.html)

## 脱敏发生在入库之前

查询串可能包含凭据，路径的动态段也可能包含账号或重置 Token。解析器丢弃查询串及片段，以固定路由表保留最长匹配的已知路由，将其余部分收敛为 `/:redacted`。它不解码百分号转义，不回显原始目标，也不保留用户、Referer、User-Agent 或原始日志行。例如 `/api/v1/users/42?token=demo` 变成 `/api/v1/users/:redacted`。这种保守处理让路径筛选较粗，但只允许预先选定的路由文字进入数据库。只接受站内路径和 `OPTIONS *`，含 URL authority 的目标会被拒绝。

## 为什么统一事件模型

SSH JSON、SSH 文本和 Nginx 文本最终都产生 `SecurityEvent`。源 IP、时间和事件类型是共有字段，HTTP 方法、脱敏路径和状态放进 HTTP 专用属性。V005 用 CHECK 约束保持类型与列值一致。SSH 的读取响应继续省略 HTTP 字段。Log Explorer 通过固定 SQL 片段绑定 HTTP 方法、状态及脱敏路径，仍可与来源、IP 和时间组合。[统一模型](../../backend/src/main/java/com/aisecurityloganalyzer/log/model/SecurityEvent.java) · [V005](../../backend/src/main/resources/db/migration/V005__http_event_attributes.sql) · [查询 Repository](../../backend/src/main/java/com/aisecurityloganalyzer/log/repository/LogRepository.java)

SSH 与 Nginx 共用文本批次读取和逐行错误处理。请求体限制为 64 KiB 和 100 行。Nginx 返回拒绝行号、导入统计和前 10 条脱敏预览。普通 Combined 文本没有稳定 ID，两条字节完全相同的行可能是真实的两次请求，因此仍分别计数。稳定事件 ID 去重保留在 SSH JSON 路径。[导入控制器](../../backend/src/main/java/com/aisecurityloganalyzer/demo/api/TextImportController.java)

## 复习练习

1. 运行 `check-nginx.py`，找到验证 IPv6、带偏移时间、拒绝行和脱敏的断言。解释查询串被删除后，动态路径为什么还要处理。
2. 在工作台导入样本，用 GET、404 和 `/api/v1/users/:redacted` 筛选日志。对照导入预览与详情查看哪些字段会持久化。
3. 想一想采集端若提供稳定 ID，应该在哪个边界生成并保存它，才能区分网络重试和内容恰好相同的两次请求。[HTTP 集成验证](../../backend/scripts/check-nginx.py)
