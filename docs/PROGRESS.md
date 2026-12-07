# 开发进度

更新日期 2026-12-07

## 当前交付

开发按个人项目节奏推进。已跑通本机合成 SSH JSON 导入、阈值告警和证据查询。下一段开发补常用日志解析和最小查询界面，再接入认证与知识库。公开访问和真实日志接入依赖认证。

| ID | 任务 | 状态 | 依据 / 下一步 |
|---|---|---|---|
| INIT-001 | 项目目标与技术栈 | DONE | Java 21、Spring Boot、React、PostgreSQL + pgvector |
| INIT-002 | 开发路线图 | DONE | 按业务切片推进，先本地，后部署 |
| INIT-003 | 软件需求规格说明书 | DRAFT DELIVERED | [SRS](REQUIREMENTS.md) 保留长期需求 |
| INIT-004 | 详细系统架构设计 | DONE | 负责人已评审，先实施最小闭环 |
| INIT-005 | 数据库字段及索引设计 | DONE | [当前设计](DATABASE.md) 已在原生 PostgreSQL 应用。原始全量草案归档 |
| INIT-006 | 本地开发环境 | DONE (USER CONFIRMED) | Windows 由负责人确认。macOS 原生数据库与 Java 21 的本次验收见下表 |
| INIT-007 | GitHub 仓库初始化 | DONE | 使用 SSH 和 `git ls-remote` 核验 GitHub `origin/main` 可访问 |
| INIT-008 | Spring Boot 初始化 | DONE | Maven Wrapper 构建和本机 HTTP 验收通过 |
| INIT-009 | React + TypeScript 初始化 | TODO | 待接告警与证据展示 |
| INIT-010 | 项目专用 PostgreSQL + pgvector | IN PROGRESS | 本机项目库已应用 V001，pgvector 待知识库阶段接入 |
| INIT-011 | 前后端及数据库连通测试 | IN PROGRESS | 后端与本机数据库通过，前端待接入 |
| INIT-012 | 发布 v0.1.0 骨架版本 | TODO | 待基本界面和使用说明 |

## 本机验收

| 检查 | 实际结果 |
|---|---|
| Java / Maven | 默认 Java 仍为 25。使用临时 Temurin Java 21.0.13.1，通过 Maven Wrapper 3.9.11 执行 `./mvnw package` 并运行 JAR |
| Spring Boot | 使用 4.1.3 稳定版，Spring AI 依赖随知识库和 AI 功能引入。[Spring Boot 4.1 系统要求](https://docs.spring.io/spring-boot/4.1/system-requirements.html) |
| PostgreSQL / Flyway | Homebrew PostgreSQL 19.0 的临时本机实例应用 V001，迁移历史记录 `001` 成功。pgvector 0.8.7 的本机余弦查询通过 |
| HTTP 回归 | 4 条事件无告警，第 5 条触发且可查看证据。重复事件、窗口与来源边界、无效 IP 导致整批回滚、非法输入以及同源并发批次均通过。回归脚本见 [check-demo.py](../backend/scripts/check-demo.py) |
| 环境边界 | 启动验证只使用临时数据库和本机端口，结束后关闭服务。React、登录、其他规则及真实云端调用待接入 |

## 本地开发库迁移

2026-12-07 使用 `wqf` 无密码连接 `127.0.0.1:5432/security_log_analyzer`。以 Spring Boot JAR 的非 Web 模式执行 Flyway，再用 `psql` 核验 V001 成功及三张业务表。项目库当前未启用 pgvector。Flyway 提示 PostgreSQL 19 高于该版本已验证的 PostgreSQL 18，本次迁移实际成功。

## 后续切片

1. 增加日志解析和告警详情页面，补最小登录后再扩大使用范围。
2. 在确定性流程稳定后，接 Markdown/TXT 检索、Mock 分析和 Markdown 报告。
3. 有实际需要时再增加异步检测、数据清理与容器部署。真实云端接入按 [ADR-001](adr/ADR-001-AI-Provider-Selection.md) 单独确认。
