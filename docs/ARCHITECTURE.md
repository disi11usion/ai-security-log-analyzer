# Architecture — 初步系统架构概览

| 属性 | 值 |
|---|---|
| 状态 | 初步设计 / 待评审 |
| 日期 | 2026-12-06 |
| 关联任务 | INIT-004（尚未完成） |
| 需求基线 | [SRS v1.0-draft](REQUIREMENTS.md) |

本文件归档已讨论的架构方向，不替代下一阶段正式架构设计。若有冲突，以评审后的 SRS 为准。

## 1. 系统边界

```mermaid
flowchart TD
    U[Administrator / Security Analyst] --> FE[React + Vite + TypeScript]
    FE -->|REST JSON| API[Spring Boot API + Spring Security]
    C[Ingestion Client] -->|Source credential| API
    subgraph APP[Java 21 Modular Monolith]
      API --> LOG[Log Management]
      API --> ALT[Alert Management]
      API --> KB[Knowledge Base]
      API --> AI[AI Risk Analysis]
      API --> REP[Dashboard / Reports]
      LOG --> DET[Detection Engine]
      DET --> ALT
      AI --> ALT
      AI --> KB
      AI --> SAFE[Sanitization and Budget Guard]
      KB --> SAFE
    end
    LOG --> DB[(PostgreSQL)]
    DET --> DB
    ALT --> DB
    KB --> VEC[(pgvector / same PostgreSQL instance)]
    AI --> DB
    REP --> DB
    SAFE -->|HTTPS / minimum sanitized data| CLOUD[Cloud Chat and Embedding API]
```

第一版不依赖 Kafka、Redis、Kubernetes 或本地 GPU；不要求云端 AI 可用才能完成基础检测与告警。前端不直接调用模型，不持有模型密钥。

## 2. 初步模块职责

| 模块 | 职责 |
|---|---|
| common/config | 通用错误、配置、基础组件 |
| auth | 用户认证、RBAC、采集凭据与审计 |
| log | 日志源、上传/API、解析、标准化、查询 |
| detection | 规则版本、事件时间窗口、幂等检测与任务 |
| alert | 告警、证据关联、调查状态与历史 |
| knowledge | 文档版本、分块、Embedding、检索 |
| ai | 脱敏、提示词、模型调用、预算、输出及引用校验 |
| dashboard | 日志和告警统计 |
| report | 调查报告、汇总报告与 Markdown 导出 |

拟采用 Package by Feature，模块内部按需要组织 Controller、Service、Repository、DTO、Entity。具体包名、模块依赖规则与 API 路径待定。

## 3. 关键链路

- 日志先持久化，同时可靠登记检测任务；任务失败不得撤销已经确认入库的日志。事务、任务恢复与重试机制由 INIT-004 定稿。
- 检测按事件时间和来源分组，使用固定 UTC 窗口、版本化规则及幂等告警键。详细迟到事件语义以 SRS 为依据。
- 分析员手动触发异步 AI 任务；筛选并脱敏证据、检索知识、检查预算、调用模型、校验结构和引用，再存储结果。知识向量化与查询向量化也属于云端出站，必须遵守隐私与成本控制。
- LLM 不具备命令执行、权限变更或自动处置能力；规则严重度、人工调查状态与 AI 评估彼此独立。
- UI 通过 REST 查询异步任务状态；SSE 后置。云端 AI 禁用时基础业务继续运行。

## 4. 初步数据实体

用户/角色、日志源/导入批次/日志、检测规则及版本/检测任务、告警/证据/处理历史、知识文档及版本/分块/向量、AI 分析/引用/调用记录、报告、审计记录。物理表、字段、约束、索引和 Flyway 迁移由 INIT-005 设计，本文不提供已创建数据库的承诺。

## 5. 开发与部署

- macOS（拟主环境）、Windows（备用）、Linux 容器（部署目标）。
- Maven Wrapper、前端锁文件、Docker Compose 和 Flyway 保证环境可复现。
- PostgreSQL + pgvector 可共用一个数据库实例；具体容器版本、ARM64/AMD64 支持及健康检查待验证。
- CI 使用 GitHub Actions；真实 API 调用不作为普通 CI 必需步骤，采用 Mock 执行确定性测试。

## 6. INIT-004 待交付

详细模块依赖与接口；认证会话/Token 撤销；持久化任务及事务边界；检测并发和重试；RAG 分块与模型空间策略；出站安全、错误契约、预算并发控制；部署拓扑和版本兼容验证。完成设计评审后更新本文件状态。
