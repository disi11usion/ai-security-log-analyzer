# AI Security Log Analyzer

个人学习和作品展示项目。先跑通日志导入、规则告警和证据查询，再接前端、知识库和 AI 分析。

当前后端采用 Java 21、Spring Boot、Maven Wrapper、PostgreSQL 和 Flyway。macOS 本地开发，容器部署后置。

## 本地运行

准备 Java 21 和正在运行的本机 PostgreSQL。首次使用时创建一个空的 `security_log_analyzer` 数据库，然后运行：

```bash
export DATABASE_USERNAME="$(id -un)"
cd backend
./mvnw spring-boot:run
```

如数据库账号不同，设置 `DATABASE_USERNAME`。默认连接 `127.0.0.1:5432/security_log_analyzer`。可通过 `DATABASE_URL` 和 `DATABASE_PASSWORD` 覆盖连接配置。启动时 Flyway 创建演示所需的三张表。

## 运行一个例子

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

- [开发进度](docs/PROGRESS.md)
- [当前数据库](docs/DATABASE.md)
- [架构与后续设计](docs/ARCHITECTURE.md)
- [长期需求草案](docs/REQUIREMENTS.md)
