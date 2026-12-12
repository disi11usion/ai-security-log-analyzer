# ENG-002 · 如何判断 CI 真的验证了项目

2026-12-12，基线 `dev@e54df6d` 加本地 ENG-001 变更。关联 NFR-ENG-01～04、NFR-TEST-01 和 AT-10 的工程部分。DRAFT DELIVERED，已自审，待远端运行、独立评审和人工批准。业务接口、权限、数据模型均未调整。

## 五个设计决策

1. [Core CI](../../.github/workflows/ci.yml) 在所有 PR 和 dev/main 推送时运行。前端和后端两个作业可并行，超时分别为 10 和 25 分钟。只读 contents 权限，checkout 不保留凭据，Actions 固定提交 SHA。无需模型或部署凭据。构建、测试或扫描工具执行失败会将相应作业标红。覆盖率数值、候选依赖规则和漏洞条目只报告，未设置分支保护。
2. [Maven coverage 配置](../../backend/pom.xml) 用 [JaCoCo 0.8.14](https://www.jacoco.org/jacoco/trunk/doc/changes.html) 在 JUnit 测试 JVM 中采集数据，verify 阶段生成报告。单个测试 JVM 每次覆盖旧数据。如果以后启用多进程并发，需要分别写文件再合并。独立启动的服务 JVM 不在本次统计范围内。
3. [隔离库启动器](../../backend/scripts/check-core.py) 用临时目录、随机端口、合成口令和本机回环地址运行原生 PostgreSQL，每套脚本单独建库并启动 JAR。通过白名单传入环境，避免读取开发库配置。核对数据库名、端口、JDBC 会话和成功迁移文件顺序，结束后关闭进程并清理临时目录。每套应用启动最多 60 秒，业务脚本最多 90 秒。启动探针依赖管理员初始化日志，修改该日志时需同步更新。
4. [质量摘要](../../backend/scripts/quality-report.py) 读取 JaCoCo 顶层计数器，用 JDK 自带 jdeps 检查字节码。跨模块依赖从 13 条边起步，common 反向依赖业务、log 或 detection 引用 analysis 会标记 REVIEW。反射和运行时注入仍需人工复核。归档保留七天，只收集处理后的测试 XML、JaCoCo XML、模块与覆盖率摘要、集成结果及依赖摘要。JUnit 去除 JVM 属性、输出流和异常正文，便于控制披露范围，代价是定位失败可能需要本地复跑。
5. [依赖检查](../../backend/scripts/scan-dependencies.sh) 使用 Trivy 0.77.0，分别用 rootfs 识别打包 JAR、用 fs 读取 [Bun 锁文件](https://trivy.dev/docs/latest/coverage/language/nodejs/) 并包含开发依赖。禁止遥测和在线依赖识别，首次执行仍需下载公开漏洞库和 Java 索引。只把 JAR、bun.lock 和 package.json 放进临时扫描目录。任一端没识别到包即失败，防止把空扫描当作零发现。

## 复验与实际结果

兼容范围以稳定版为准，^ 表示包含指定下限，排除下一主版本。CI 为构建工具选择范围内的固定版本，数据库软件包允许兼容更新。

| 工具 | 接受范围 | CI 选择 |
|---|---|---|
| Python | ≥3.15.2 且 <4 | 3.15.3，与本机一致 |
| Java | 25.x | Temurin 25.0.2+10 |
| Maven | ≥3.9.11 且 <4 | Wrapper 3.9.11 |
| Bun | ≥1.4.5 且 <2 | 1.4.5 |
| PostgreSQL | ≥19.0 且 <20 | PostgreSQL 19 软件包 |
| pgvector | ≥1.0.0 且 <2 | postgresql-19-pgvector，校验已安装扩展 |

[工具链检查](../../backend/scripts/check-toolchain.py) 从当前 Python 解释器及 Maven Wrapper 输出读取版本，防止 JAVA_HOME 和 PATH 指向不同 JDK 时漏检 Maven 使用的版本。前端读取 engines.bun，数据库按实际连接校验。2026-12-12 使用模拟值验证 Python、Maven、Java 下限与越界，数据库版本 6 组、Bun 版本 4 组均符合预期。

在仓库根目录执行。另需原生 PostgreSQL 命令行、Trivy 和 actionlint。以非 root 用户运行。首次构建需要拉取依赖。

```bash
python3 backend/scripts/check-toolchain.py
(cd backend && ./mvnw -B -ntp -Pcoverage verify)
python3 backend/scripts/quality-report.py
python3 backend/scripts/check-core.py
(cd frontend && bun install --frozen-lockfile && bun run build)
bash backend/scripts/scan-dependencies.sh
actionlint .github/workflows/ci.yml
```

| 范围 | 2026-12-12 macOS ARM64 本地结果 |
|---|---|
| Maven Wrapper 3.9.11 / Java 25.0.2 | 7 类 22 测试通过，0 跳过，离线复跑结果一致 |
| 全后端 JUnit 基线 | 148 个被分析的类，无自定义排除。行 419 / 1574 = 26.62%，分支 228 / 733 = 31.11% |
| 隔离数据库 | PostgreSQL 19.0 / pgvector 1.0.0，连续两轮 demo、mock-analysis 均通过，每库 V001–V009 成功。覆盖去重、权限拒绝、租约竞争条件与耗尽，见 [ENG-001](eng-001-core-checks.md) |
| 前端 | 本地用额外的 `--offline` 复用缓存，冻结安装、类型检查及构建通过，主包 763.61 kB 警告保留 |
| 静态检查 | actionlint 1.7.12、bash -n 通过。jdeps 13 条跨模块边，未触发候选规则 |
| 依赖安全 | 12 月 12 日公共库快照，JAR 80 包、Bun 144 包，均 0 条发现。未覆盖主机、构建工具和所有供应链风险 |

手动负向检查用模拟查询结果分别替换目标库名、移除 JDBC 会话、少返回一条迁移，三次均触发失败。另解析脱敏 XML，确认仍有 22 个用例且无 properties、system-out 和 system-err。

**前端运行时。** [package.json](../../frontend/package.json) 中的 tsc 和 Vite 都显式使用 [Bun 的 --bun 选项](https://bun.sh/docs/runtime#bun)，避免机器上有 Node.js 时 tsc 根据 shebang 切换运行时。保留类型检查和锁文件。用临时 PATH 中返回 91 的 node 替身验证，原命令调用 node 并失败，新命令在该环境和普通环境下均通过。此验证使用本地依赖缓存，未覆盖全新 Ubuntu 安装。

**解释分母。** 总体覆盖率为已覆盖数除以已覆盖数与未覆盖数之和，分母为零显示 N/A。它不能代表核心模块目标达成情况，也没有计算 PR 新增代码覆盖率。下一轮可优先补固定规则窗口与解析失败单测。确定比较基准和测试范围后再评审阈值。

**数据库版本对齐。** GitHub 托管 Ubuntu 24.04 选用 [Temurin 25.0.2+10](https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.2%2B10) 和 [PostgreSQL 官方 APT 仓库](https://www.postgresql.org/download/linux/ubuntu/)的 postgresql-19、postgresql-client-19、postgresql-19-pgvector。固定主版本，允许补丁和扩展更新。把 19 的 bin 目录放在 PATH 前面，再从实际连接读取 server_version_num 校验主版本，避免只验证客户端。core.txt 同时记录服务端和扩展版本。2026-12-12 调整后本地两套测试均报告 PostgreSQL 19.0、pgvector 1.0.0、9 条迁移。模拟查询验证 16.10 被拒绝、19.1 被接受。

**未验证。** 尚未运行真实 Actions、验证制品下载、旧库升级、Windows、容器或压测。未调用真实模型。远端写入和门禁启用另需授权。

## 独立练习

为质量摘要增加模块级行覆盖率表，按包名合并 covered 和 missed，构造两个规模不同的包验证加权结果，再为零分母写测试。

## 面试问题

1. 为什么 HTTP 烟测通过不会提高本次 JaCoCo 数值？
2. 怎样证明后端连接了刚创建的数据库？
3. 如何区分漏洞库不可用、扫描输入为空和零发现？
4. 哪些依赖关系无法通过 jdeps 发现？

建议提交 `ci: verify core flows and report coverage and dependencies`。
