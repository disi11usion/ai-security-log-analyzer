# AI Security Log Analyzer

个人学习和作品展示项目。当前可在本地页面导入合成 SSH 失败日志、查看告警和证据。知识库与 AI 分析是后续切片。

当前后端采用 Java 21、Spring Boot、Maven Wrapper、PostgreSQL 和 Flyway。macOS 本地开发，容器部署后置。

## 本地运行

准备 Java 21 和正在运行的本机 PostgreSQL，确保 PostgreSQL 服务端已安装与其主版本匹配的 pgvector。首次使用时创建一个空的 `security_log_analyzer` 数据库，并将 [backend/.env.example](backend/.env.example) 复制到 Git 忽略的 `backend/.env`。填写本机 PostgreSQL 的用户名和密码，确认 JDBC 地址，再运行：

```bash
cd backend
./mvnw spring-boot:run
```

Spring Boot 从项目根目录或 `backend/` 启动时都会读取 `.env`，配置值不加引号。`SERVER_ADDRESS` 是后端的监听地址，本地演示使用 `127.0.0.1`。`DATABASE_URL` 是 JDBC 地址，`DATABASE_USERNAME` 和 `DATABASE_PASSWORD` 用于数据库认证。启动时 Flyway 创建三张演示表并启用 `vector` 扩展。若迁移账号无权创建该扩展，由数据库管理员在项目库预先启用。

## 前端告警工作台

后端在 `127.0.0.1:8080` 启动后，在另一个终端运行：

```bash
cd frontend
bun install --frozen-lockfile
bun run dev
```

打开 [告警工作台](http://127.0.0.1:5173)。点击“导入示例”，然后选择“查看证据”。在空库首次导入时预计新增 5 条事件并生成 1 条告警。再次导入同一批样本时预计新增 0 条、重复 5 条。Vite 默认将 `/api` 代理到本机后端，可用 `DEMO_BACKEND_URL` 覆盖后端地址。

在 `frontend/` 执行 `bun run build` 可检查 TypeScript 并构建静态文件。

页面也支持导入原始 SSH 文本。展开“导入 SSH 文本日志”，用“填入合成样本”观察有效记录、拒绝原因和告警证据。传统 syslog 时间需要日志来源的年份和时区。[SSH 文本导入学习笔记](docs/learning/ssh-text-ingestion.md)

## 日志查询

在工作台点击“日志查询”，也可以打开 [Log Explorer](http://127.0.0.1:5173/logs)。筛选支持来源、源 IP、事件类型和 UTC 时间范围。每页默认 50 条，最多 200 条。点击“详情”可以查看事件时间、接收时间及事件 ID。

后端接口位于 `/api/v1/demo`：

| 路径 | 用途 |
|---|---|
| `GET /logs` | 查询参数为 `sourceKey`、`sourceIp`、`eventType`、`from`、`to`、`page`、`size`。页码从 0 开始，时间使用带偏移的 ISO 8601，范围为 `[from, to)` |
| `GET /logs/{id}` | 按 UUID 获取日志详情 |
| `GET /log-sources` | 获取日志来源列表 |

例如，`curl -fsS 'http://127.0.0.1:8080/api/v1/demo/logs?sourceKey=ssh-sample&eventType=AUTH_FAILURE'`。底层设计、索引和验收步骤见 [LOG-001 学习笔记](docs/learning/log-explorer.md)。

## 使用 curl 测试接口

后端默认只监听 `127.0.0.1`。当前接口用于无登录的本地合成数据演示。

```bash
curl -fsS http://127.0.0.1:8080/api/v1/demo/sources/ssh-sample/ssh-failures \
  -H 'Content-Type: application/json' \
  -d '{"events":[
    {"externalEventId":"ssh-1","eventTime":"2026-12-06T07:00:00Z","sourceIp":"192.0.2.44"},
    {"externalEventId":"ssh-2","eventTime":"2026-12-06T07:00:05Z","sourceIp":"192.0.2.44"},
    {"externalEventId":"ssh-3","eventTime":"2026-12-06T07:00:10Z","sourceIp":"192.0.2.44"},
    {"externalEventId":"ssh-4","eventTime":"2026-12-06T07:00:15Z","sourceIp":"192.0.2.44"},
    {"externalEventId":"ssh-5","eventTime":"2026-12-06T07:00:20Z","sourceIp":"192.0.2.44"}
  ]}'
curl -fsS http://127.0.0.1:8080/api/v1/demo/alerts
```

同一来源和源 IP 在固定的 5 分钟 UTC 窗口内累计 5 条 SSH 失败时产生一条告警。将返回的 ID 加到 `GET /api/v1/demo/alerts/{id}` 可查看证据。重复提交带相同外部事件 ID 的日志会计为重复。跨窗口的事件分开统计。

针对空的本地测试库运行 `python3 backend/scripts/check-demo.py` 可以复验阈值、去重和并发导入。脚本会写入合成记录。

## 项目文档

- [v0.1.0 本地演示说明](docs/releases/v0.1.0.md)
- [开发进度](docs/PROGRESS.md)
- [当前数据库](docs/DATABASE.md)
- [架构与后续设计](docs/ARCHITECTURE.md)
- [长期需求草案](docs/REQUIREMENTS.md)
