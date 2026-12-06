# AI Security Log Analyzer

AI-Powered Security Log Analysis & Risk Intelligence Platform（智能安全日志分析平台）

**当前快照：2026-12-06 · Phase 1 / 初始化 · 规划与需求阶段（pre-v0.1.0）**

面向技术学习、GitHub 作品展示与 AI 安全研发求职的轻量级 SIEM 风格项目。以确定性规则检测为基础，通过 RAG 和云端 LLM 提供有证据支撑的风险分析，不自动执行处置命令。

## 技术栈

Java 21 · Spring Boot · Spring AI · Spring Security · Maven · PostgreSQL · pgvector · Flyway · React · Vite · TypeScript · Docker Compose。

拟采用模块化单体、单组织 RBAC、云端 Chat/Embedding 和本地向量存储。具体依赖版本尚未锁定；macOS 拟为主开发环境，Windows 为备用，Linux 容器为部署目标。

## 核心功能（计划）

- SSH/Linux auth、Nginx、JSON 日志采集、解析、存储及查询。
- 固定时间窗口异常检测、告警、证据关联及人工调查。
- Markdown/TXT 安全知识库、向量检索和来源追踪。
- 手动发起异步 AI 风险分析、脱敏、结构化输出与引用核验。
- 安全看板、Markdown 报告、审计及成本控制。

## 当前仓库内容

| 路径 | 状态 |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | INIT-003 SRS 原始草案，待评审 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 初步架构概览，非 INIT-004 正式交付 |
| [docs/PROGRESS.md](docs/PROGRESS.md) | 当前开发进度及后续路线图 |
| [docs/adr/ADR-001-AI-Provider-Selection.md](docs/adr/ADR-001-AI-Provider-Selection.md) | AI 供应商及预算建议，待批准与验证 |
| backend/ | 待初始化 |
| frontend/ | 待初始化 |
| infrastructure/ | 待配置 |
| datasets/ | 待准备合成演示数据 |
| .github/workflows/ | 待配置 CI |

## 如何开始

当前是项目文档与目录结构快照，不包含可运行的应用、数据库迁移或 Docker Compose 服务定义。因此暂不能执行 `mvn spring-boot:run`、`bun run dev` 或 `docker compose up` 启动平台。

1. 阅读并评审 SRS。
2. 完成 INIT-004 详细架构设计与 INIT-005 数据库设计。
3. 初始化 Git 仓库及后端、前端、数据库服务。
4. 配置真实云端 API 前先确认模型可用性、费用及数据处理政策；默认使用合成数据与 Mock 测试。

可选 Git 初始化（本目录尚未建立 Git 历史）：

```bash
git init -b main
git add .
git commit -m "docs: bootstrap project planning baseline"
```

## 安全与许可

禁止提交 API Key、密码、真实未授权日志或个人数据。所有日志、模型输出及知识文档均视为不可信输入。公开发布前需确认项目许可及第三方知识材料授权；本快照未替项目负责人选择开源许可证。
