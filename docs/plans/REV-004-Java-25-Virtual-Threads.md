# REV-004 · Java 25 虚拟线程迁移审计与实施计划

**REV-004 · IN PROGRESS · 2026-12-14**。负责人批准 [ADR-011](../adr/ADR-011-Virtual-Thread-Execution.md) 与 9+1 分配。第 1～4 节保留 Stage A 基线，后续实施和验证见第 8～9 节。独立评审及后端镜像验证仍待办。

## 1. 基线与范围

- 本地 dev、origin/dev 和远端 dev 核对为 `cb5148aeddbfc9fb3f794d7e671adf76120560d6`，开始时工作区干净。远端 main 为 `446909e`。目标是应用自有任务默认使用虚拟线程，保留入口、事务、授权、费用及故障恢复契约。
- 依据 [需求](../REQUIREMENTS.md)、[架构](../ARCHITECTURE.md)、[进度](../PROGRESS.md)、ADR-001～010、[质量策略](../engineering/QUALITY_STRATEGY.md)、[开发流程](../engineering/AI_DEVELOPMENT_WORKFLOW.md)、[数据访问规范](../engineering/DATA_ACCESS_GUIDELINES.md)、[LOG-003](LOG-003-Detection-Queue-and-Ingestion-Idempotency.md)、[REV-003](REV-003-Reliability-Hardening.md)和 [12 月计划](REV-002-December-Two-Stage-Sprint.md)。SRS 仍为草案。
- 两处时间差。ADR-008 中的 Boot 4.1 / Spring AI 2.0 是升级时记录，当前按 ADR-009 与 POM。架构的 REV-003 表只列当时三组，AI-003 已加意图调度。REV-004 插到 ANO-001A 前，未调整里程碑。LOG-003B 的采集和检查点尚无运行线程。
- 不变更规则、水位、历史事件、数据库结构、API、角色、预留与计量、模型及自动化开关。不启用云端、不部署、不扩并发。任何改变资源分配或 SQL 行为的建议须评审。

## 2. 兼容性与临时运行探针

| 层 | 基线与证据 | 结论 |
|---|---|---|
| 本机 | check-toolchain.py 通过，Java 25.0.2+10-69、Maven 3.9.11、Wrapper 3.3.4、Python 3.15.3。jcmd、jfr 可用 | Java 编译目标 25，无 preview |
| 后端 | [POM](../../backend/pom.xml) 及可执行 JAR 包含 Boot 4.2.0、Spring Framework 7.1.0、Tomcat 11.0.30、Spring AI Model 2.1.0、Session JDBC 4.2.0、HikariCP 7.1.0、PG JDBC 42.7.15、Flyway 13.13.0。JaCoCo 0.8.14 | [Boot 支持范围](https://docs.spring.io/spring-boot/system-requirements.html)覆盖 Java 25。构建、启动、测试通过，仅代表已执行路径 |
| CI | [工作流](../../.github/workflows/ci.yml) 使用 Ubuntu 24.04、Temurin 25.0.2+10 和按摘要固定的 pgvector 服务。[基线 push 运行](https://github.com/disi11usion/ai-security-log-analyzer/actions/runs/49224399603) 的 Backend and PostgreSQL、Frontend build 均成功 | 已有 dev 提交的证据，本次未触发 CI |
| Docker | 仓库无后端 Dockerfile 或 Compose。CI 服务镜像运行 PostgreSQL 19 与 pgvector 1.0.0，未承载 JVM | **后端镜像 NOT RUN**。DEP-001 或另行批准后核验镜像内 java -version、容器 CPU/内存识别、PID 1 信号、实际退出及重启恢复 |

本机在临时目录解包构建产物依赖，复用 check-core.py 创建一次性 PostgreSQL，清空外部业务配置，只注入临时数据库和合成登录配置。以原应用类和临时 Servlet Filter 两次启动回环服务器，第二次仅加两个命令行属性。Filter 在请求线程记录 isVirtual()，另向 applicationTaskExecutor 提交同样的检查。读取 TaskScheduler Bean、Hikari 属性和平台线程名，关闭上下文并确认进程退出。探针位于忽略的构建目录，未加入测试源码。

| 项目 | 原配置 | virtual.enabled 与 keep-alive 同开 |
|---|---|---|
| GET /api/v1/auth/csrf | 200，平台线程 | 200，虚拟线程 |
| applicationTaskExecutor | ThreadPoolTaskExecutor，isVirtual=false | SimpleAsyncTaskExecutor，isVirtual=true |
| TaskScheduler Bean | 0 | 0 |
| 手工消费者 | 5 个非守护平台线程 | 同样 5 个 |
| 其他 | spring-session-1 为平台线程 | spring-session-1 仍在，出现非守护 keep-alive |
| Hikari 上限 / 借用等待 | 10 / 30000 ms | 10 / 30000 ms |

结果与 [Boot 执行器](https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html) 和 [守护线程说明](https://docs.spring.io/spring-boot/reference/features/spring-application.html) 一致。对 4.2.0 的 SpringApplication 和内部 KeepAlive 做 javap 检查，属性开启后由上下文刷新启动保活线程，关闭时终止。一次性非 Web 入口需防止执行完成仍驻留。平台线程枚举不能证明虚拟线程消失，B 要在任务内部断言并跟踪退出。没有用探针替代性能或停机测试。

## 3. 所有权与迁移清单

源码路径相对 [Java 根目录](../../backend/src/main/java/com/aisecurityloganalyzer/)，SQL 见 [resources/sql](../../backend/src/main/resources/sql/)。下表描述当前行为，最后一列为拟议变化。

| 所有者 / 入口 | 工作、容量与阻塞 | 事务、取消与关闭 | 去向 |
|---|---|---|---|
| Boot/Tomcat、MVC、Security、Session | 同步请求，认证、JDBC、查询、导入和部分检索等待。线程上限不能替代数据库限额 | 请求内事务和身份，Servlet 生命周期由容器管理 | Web 开启两项属性，验证认证、拒绝、CSRF 和退出 |
| Boot applicationTaskExecutor | 框架默认异步入口，未找到业务 @Async | 由上下文销毁，不自动继承调用方事务 | 使用自动配置，不接收队列任务 |
| [common/WorkerPool](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerPool.java) | 每组 newScheduledThreadPool + ofPlatform，Ready 同步监听，固定延迟；按槽错峰，每轮最多一个 runOne | 仅 Web。各 Bean 独立 PreDestroy，shutdown → grace → shutdownNow → 再等 12 s。中断路径未再等，超时仍标 STOPPED | 四组统一关门，各自独立排空，具名虚拟线程按轮执行 |
| detection/application/DetectionWorker | detection.worker，2 槽、250 ms。批次分类及窗口聚合含 CPU、行锁和 JDBC | claim 5 s，complete 60 s，回滚后独立恢复 5 s。中断检查与提交前检查 | 不拆分单批事务，不并行处理同来源，不改变 conditional update |
| analysis/application/IntentWorker | analysis-dispatch.worker，1 槽、250 ms。锁策略和意图，读证据、生成快照 | REPEATABLE_READ 5 s，SKIP LOCKED，失败回滚后且未中断才另开事务条件标记，延迟 2 s，最多 3 次 | 继续隔离，无外呼或模型等待 |
| analysis/application/AnalysisWorker | analysis.worker，1 槽、500 ms。检索、Mock、结构校验。数据库跨实例最多一个有效分析租约 | claim 5 s、admit 3 s、complete 5 s 各自事务。推理在事务外，丢租中断 owner，最终复核授权 | 每轮持有自己的心跳和中断，不跨轮复用 |
| analysis/application/LeasePulse | 每次分析已有独立虚拟线程，每 10 s 续租，checkpoint 同步续租。synchronized 包含 JDBC | renew 3 s。关闭发中断但未 join，慢 JDBC 会拖住状态锁 | 保留独立心跳，限时退出，隔离续租连接，见 ADR |
| knowledge/application/VectorIndexWorker | vector-index.worker，1 槽、500 ms。每批 ≤24，事务外嵌入；禁用 Embedding 时不启动 | expire / claim 分语句，领取用 SKIP LOCKED。IndexTransactions.save 续租与插入同事务，publish 锁目录复核后发布。失败按现有策略处理 | 保留版本、空间、撤回和重试边界，补取消、等锁过期测试 |
| knowledge/embedding/EmbeddingInvoker | 已用虚拟线程工厂，ThreadPoolExecutor 0～4、SynchronousQueue、空闲 30 s，索引和查询共用 | get 最长 5 s，超时或中断 cancel(true)，关闭只 shutdownNow，底层未必已退出 | 每调用一线程，独立 4 许可，无等待队列，实际退出后释放 |
| VectorRetrievalService、common/LoopbackFixture | 检索在调用方执行，特定查询错误 100 ms 后复核重试。回环 Chat 与 Embedding 共用另一套 4 许可 | 阻塞 HTTP，有界请求与响应，预留、结算、finally 释放，查询中断恢复标志 | 保持原重试和账本语义，禁止叠加自动重试 |
| 维护与故障恢复 | 过期回收在各自 claim 路径，检测管理员恢复经 HTTP。迁移、启动初始化在调用线程 | 遵循原事务及 fencing；无额外定时扫描线程 | 保留同步边界，不引入额外进程 |
| evaluation/cloudflare/CloudflareSmoke、ProbeExecutor、CloudflareTransport | 非 Web 一次性入口，ProbeExecutor 同步。JDK HttpClient.sendAsync 返回 Future，按剩余期限 get，无自建执行器 | 中断及超时取消，finally 请求关闭客户端；已发送时结果可能未知 | JDK 内部网络线程保留，非 Web 禁止保活，离线验证关闭和记账，不执行真实调用 |
| JVM、容器及第三方 | carrier、GC、JIT、Tomcat 接入/轮询、Spring Session 清理、Boot 保活、Hikari 维护、驱动与网络基础设施 | 框架或 JVM 所有，生命周期随各自组件 | 允许平台线程，保活有意采用非守护线程，不接管底层调度 |
| 测试夹具 | DetectionChecks、ReliabilityChecks、AnalysisLeaseChecks 用小平台池驱动独立事务；WorkerPoolTest、CloudflareTest 已用虚拟线程 | 测试驱动池作用域明确。CloudflareTest 慢响应 server.setExecutor 未保留关闭句柄 | 平台驱动保留作对照，D 补显式关闭虚拟执行器及残留检查 |

生产源码扫描覆盖 Thread 构造/工厂、Executors、ScheduledExecutorService、Future、并发集合以外的任务分派、注解、并行流和上下文。未发现直接 new Thread、业务 CompletableFuture 异步链、显式 commonPool、parallelStream、@Async、@Scheduled、EnableAsync/EnableScheduling、自建 ThreadLocal 或 MDC 传播。不能据此推断第三方内部完全没有异步执行。[Spring 调度说明](https://docs.spring.io/spring-framework/reference/integration/scheduling.html)指出 SimpleAsyncTaskScheduler 的 fixed-delay 工作共用调度线程，避免将四组直接改成该模式。

## 4. 必须保持的行为与待查风险

1. **FR-LOG-02/05、FR-DET-02/04/05、DR-03**。导入幂等、批次、事件和任务原子落库。同源按队头顺序、跨源独立，锁来源状态再锁任务，保留跳锁。15 s 租约，单次最长 60 s，锁/语句/事务内空闲分别 2/8/10 s。分类使用批前水位和原 5 分钟界限，仅 COUNTED 推进到 max(旧值, min(事件时间, 入库时间))。分类、告警、意图、水位及完成一次提交。
2. **REV-003 恢复**。beforeCommit 检查取消。仅 afterCompletion 确认回滚且 token 匹配后才可恢复。停机和锁竞争各可退一次，任务行单独 CAS，延迟 3 s，不逆序加锁。常规 1/4 s 退避，第三次耗尽冻结来源并保留管理员恢复。提交结果未知或失权不得退款。回滚恢复前临时清中断，finally 恢复。
3. **FR-AI-01/03/04/09、DR-09、AT-12**。保留 1003001 领取锁、1003002 准入锁、策略与人工限额。分析租约 30 s、绝对期限 120 s、最多 3 次，锁后以 clock_timestamp() 验证令牌与两个截止时间。复核用户版本或策略、证据和引用。规则事实与模型评估分离，自动路径仅 Mock。取消无法证明供应商未收件，UNKNOWN 保留预留，禁止盲目补发。令牌、神经元及费用核算不做转换。
4. **FR-KB-02～04**。索引租约 60 s，最多 3 次，按尝试数秒退避。过期、版本变化、空间变化或令牌不符不得覆盖新结果。审计发现 knowledge-index 的 renew/ready/fail 使用事务起点 now()，长时间等锁后存在过期判断偏差风险。C 先用真实 PG 阻塞并跨过截止时间复现，若证实再评审锁后实时判断的最小 SQL 修复，不改业务重试策略。
5. **生命周期**。当前 phase 检查与领取间存在窗口，逐组销毁期间其他组仍可领取。中断不证明 JDBC、供应商、心跳或事务已完成。建议同步关门、按组截止、保留必要依赖、限时核对退出，详见 [ADR-011](../adr/ADR-011-Virtual-Thread-Execution.md)。各组 threads 仍限 1 到表中默认值，delay-ms 限 100～10000，grace-ms 限 100～30000，默认 10000。保留 detection.worker.enabled、knowledge.embedding.enabled 和原 Web 条件。

## 5. 分阶段实施及验收

下表为各阶段的计划与验收条件。每阶段单独记录差异文件、决策和保持的约束、增加及实际运行的测试、失败与风险、建议提交。保留现有 CI 门禁，未经授权不提交、推送或合并。

| 阶段 | 文件与变更 | 必须取得的证据 | 建议提交 |
|---|---|---|---|
| B | application.properties、应用启动入口、common/WorkerPool、生命周期协调器及对应测试。Web 启用两个属性，迁移调度与执行，保留四组 runOne 契约 | 真实 HTTP、默认执行器和每轮任务内部 isVirtual；非 Web 进程退出；最大在途数、先有槽再领取、拒绝时零 claim、固定延迟、空闲唤醒、异常后恢复、先停后启、重复和并发启停、部分启动失败 | `refactor(runtime): run bounded worker polls on virtual threads` |
| C | DetectionWorker、IntentWorker、AnalysisWorker、VectorIndexWorker、LeasePulse、EmbeddingInvoker 及其测试。按批准方案隔离续租；没有行为差异的业务类只补契约测试 | 下方四组数据库与故障用例均通过，所有权可追溯，取消不漏许可、不多发、不误发布 | `fix(workers): isolate lease renewal and track cancellation to exit` |
| D | backend/src/test、backend/scripts、指标绑定和验证记录。按需评审 pom 依赖 | 完整回归、反复启停与故障、低基数指标、JFR、同资源对照实验和回退演练。前端 bun test、bun run build、浏览器回归及 CI 证据分列 | `test(runtime): verify concurrency limits and shutdown under load` |
| E | README、架构、ADR、进度、学习与评测记录 | 独立审查线程所有权、负面测试、事务与费用证据，记录未解决项和负责人验收。容器环境未验证时不标全部完成 | `docs(runtime): record migration evidence and rollback procedure` |

**测试设计**。使用 CountDownLatch、Barrier、Semaphore、可注入的时钟或拒绝工厂，限时等待明确事件。PostgreSQL 用独立连接、pg_locks 和数据库时间判定阻塞，不靠固定 sleep 猜测顺序。复用 WorkerPoolTest、DetectionChecks、ReliabilityChecks、AnalysisLeaseChecks、CloudflareTest 和 check-core.py。

- 检测和意图。固定两个来源，锁住 A 队头，证明 A 后继等待且 B 前进；并发重放、事务前后中断、已回滚/未知/已提交、退款各一次、第三次耗尽与恢复。核对水位、事件分类、告警和意图。策略切换、意图事务回滚与并发重领不重复调度。
- 分析。占满普通槽与普通连接，验证续租仍推进。锁住续租行跨过期限，验证不能续命；另一实例重领后旧 owner 的 renew、complete 均影响零行。断库和恢复、停用身份、撤回引用、丢租与 finish 竞态、下一轮不中断。每条退出路径均核对心跳数量归零。
- 索引与供应商。并发占满 4 个调用，拒绝第五个。覆盖提交拒绝、启动前取消、执行中超时、供应商忽略中断、返回异常、重启恢复；未退出不归还、退出只归还一次。锁住索引行直到过期再放行，核对无旧发布、无混合空间、批次可恢复。回环模拟 429、无用量、慢响应和发送后结果未知，核对调用数、预留、结算及人工对账状态。
- 生命周期。停止与进入领取同时发生、优雅完成、强制中断、协调器中断、拒绝终止、依赖关闭先后和实际进程 SIGTERM。反复创建与关闭上下文，核对子任务、执行器、心跳、连接与许可的最终数目；异常超时必须可观察，不能让测试无限等待。

## 6. 原观测与性能计划 · 实际短测见第 9 节

当前有受控日志、任务状态与局部计数。JAR 已含 Micrometer Core 1.18.0，尚无 Actuator；依赖存在不能证明已有 MeterRegistry 或导出。D 优先用现有注册表或显式最小 Micrometer 绑定，测试用 SimpleMeterRegistry。Actuator 可提供池指标与受保护端点，但需单独核对依赖、Security 规则和暴露面，与 OBS-001 协调，不默认开放管理接口。

| 指标 | 采集位置与口径 |
|---|---|
| 活动、可用容量、外呼在途 | 按组登记和实际退出维护 Gauge，分别观测模型许可、回环许可和心跳 |
| 领取、完成、失败、重试、取消、续租失败、失权 | 在已确认的状态转换处累计 Counter，空轮询单列，提交未知不算成功 |
| 执行、排队、停机时长 | Timer；首次从创建到领取，重试从下次可用到领取，业务执行到实际退出，停机从关门到结束 |
| 队深、池占用与借用耗时 | 低频只读聚合区分可运行、退避和阻塞，不逐轮 count；Hikari 按普通与续租池记录 active、pending、acquire |

仅用枚举 workload、outcome、reason、pool，禁止任务、用户、来源、异常全文、动态 URL 等标签。保留 POLL_ERROR、LEASE_LOST、RECOVERY_UNCONFIRMED、DRAIN_TIMEOUT 诊断，禁记凭据、原始日志和提示词。Java 25 JFR 与线程转储见[学习笔记](../learning/rev-004-virtual-threads.md)。

**实验方法**。在替换执行代码前保留原提交构建和配置清单。D 使用同一离线驱动对原版、仅换线程版、获批后再加连接隔离版逐一还原同一份临时库。若同步引入其他逻辑，补同一版本仅切换线程工厂的实验对照。固定数据种子、JDK、堆、CPU、PG 配置、普通/续租总连接预算、2/1/1/1 槽、节拍和本地 Mock 延迟；记录提交、硬件、OS、实际资源与 4 CPU / 8 GB / SSD 参考环境差异。

1. 正常组预置 10 万行，10 并发每页 50 条查询、100 events/s 批量导入，独立测量再混合运行。饱和组按相同阶梯加倍输入直至基线积压持续增长，固定该输入重放各版本，并单测阻塞普通连接与慢 Mock。预热 1 分钟，每组 5 分钟、交替顺序至少 3 轮，清库重建仅限一次性夹具。预先约定积压、内存和时长停止线，达到即停、记录原因并观察排空。
2. 记录接收/完成吞吐、错误与超时样本、HTTP 和入库至检测完成的 p50/p95/p99、CPU、堆和 RSS、连接等待、积压曲线、失权尝试数/领取数、SIGTERM 至退出时间。报告各轮与样本数，分母为零单列。核对已接收、完成、待处理、失败与重复数，检查额度和线程残留。
3. 对照 NFR-PERF-01～03 的查询 p95 ≤1 s、导入 ≥100 events/s、正常检测 p95 ≤5 s。任何数据一致性或授权异常即停止并保留脱敏证据。未做吞吐或延迟推断，集成套件耗时不能代表性能。正式结果和可执行驱动留 D。

## 7. Stage A 交付记录

- 仅新增本计划、[ADR-011](../adr/ADR-011-Virtual-Thread-Execution.md)、[学习笔记](../learning/rev-004-virtual-threads.md)，更新 [PROGRESS](../PROGRESS.md)。未新增永久测试；第 2 节为临时本地对照探针。
- 根目录 `python3 backend/scripts/check-toolchain.py` 通过。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 成功，66 项，失败、错误、跳过均 0。根目录 `python3 backend/scripts/check-core.py` 通过，PostgreSQL 19.0、pgvector 1.0.0、16 个迁移、10 套集成共 48.1 s；另有 REV003_PASS、Cloudflare 本地合同和账本通过。未调用真实模型。
- 自审已完成。未执行迁移后的测试、前端本地回归、性能评测、容器化后端验证或独立评审。风险包括共享连接耗尽、锁后过期、中断后资源仍在运行、HTTP 负载放大和进程停机预算。先评审 ADR 的执行方案和 9+1 连接分配，批准后方可进入 B。
- 建议提交 `docs(runtime): audit concurrency and propose Java 25 virtual thread migration`。

## 8. Stage B · Web 入口和 WorkerPool

**范围**。基于 dev 的 `cb5148a`，开始时仅有 Stage A 文档。针对 NFR-REL-01/02、FR-DET-02/04/05、FR-AI-01/09、FR-KB-02～04 保持原 runOne、数据库领取与事务边界。无依赖、迁移、API、权限、模型、配额或检测规则变化。

| 入口 | 变更与证据 |
|---|---|
| [启动类](../../backend/src/main/java/com/aisecurityloganalyzer/SecurityLogAnalyzerApplication.java)、[配置](../../backend/src/main/resources/application.properties) | Web 虚拟线程和保活默认开启，非 Web 在绑定后关闭保活。显式优雅停机，每阶段 45 s |
| [WorkerPool](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerPool.java) | 每槽一个虚拟驱动线程，每轮一个独立虚拟线程。先启动再准入，无额外队列，退出后才计固定延迟。保留 2/1/1/1 与 250/250/500/500 ms |
| [WorkerLifecycle](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerLifecycle.java) | Ready 后统一启动，准入和关门共用短锁。先关门再按宽限升序等待、取消并限时核对退出。SmartLifecycle 与 Web 优雅停机同阶段，销毁时幂等兜底。新增 POLL_START_FAILED、WORKER_SLOT_LOST、WORKERS_STOPPED 与 DRAIN_TIMEOUT 剩余数量和耗时 |
| [WorkerPoolTest](../../backend/src/test/java/com/aisecurityloganalyzer/common/WorkerPoolTest.java) | 从 2 项扩至 11 项，覆盖并发上限和隔离、延迟和中断隔离、启动拒绝与重试、准入临界区、部分启动失败、重复及并发启停、优雅和强制停机、分组宽限与协调器中断 |
| [RuntimeChecks](../../backend/src/test/java/com/aisecurityloganalyzer/common/RuntimeChecks.java)、[check-core.py](../../backend/scripts/check-core.py) | 打包后在隔离库验证 HTTP 200 的 Filter、默认执行器和工作线程均为虚拟线程，读取嵌套 SQL 资源，检查四组五槽及关闭日志。另启动非 Web JAR 验证自动退出。探针只在测试类路径，不加入生产端点 |

**回归发现**。第一轮打包集成有 8 套失败，四组出现 POLL_ERROR。禁用可继承线程变量也使上下文类加载器回到系统加载器。临时双 JAR 实验用相同 SqlLoader 读取 `detection/claim.sql`，故障版抛 FileNotFoundException，显式指定应用类加载器后成功。保留禁用继承，增加打包资源检查。修复后首次完整回归 73 项单测和 10 套集成通过，随后补充了分组宽限和协调器中断两项测试。

**限制**。本阶段只验证调度槽和轮次的退出。LeasePulse、EmbeddingInvoker 及其子资源未迁移，应用共享原有 10 个连接。Stage C 实施已批准的 9+1 隔离、续租与取消、Embedding 许可，验证索引锁等待跨期。未做饱和压测、容器停机验证和独立评审。Stage D 对照实验可从 `cb5148a` 重建平台版本，迁移前 JAR 也保留在忽略的 backend/target/rev004-baseline 目录，本机构建清理后不保证存在。

**最终验证**。根目录 `python3 backend/scripts/check-toolchain.py` 通过。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 通过 75 项，0 失败、错误与跳过。根目录 `python3 backend/scripts/check-core.py` 在隔离的 PostgreSQL 19.0 / pgvector 1.0.0 上验证 16 个迁移，10 套集成通过（49.6 s），另有 REV004 虚拟线程与退出、REV003 可靠性和 Cloudflare 本地合同与账本专项通过。仅使用回环服务与合成数据。未运行远端 CI、前端或真实模型。集成耗时仅用于复现，不能据此判断性能。

建议提交 `refactor(runtime): run bounded worker polls on virtual threads`。

## 9. Stage C～E 交付

负责人授权继续剩余阶段并推送 dev。延续 B 的并发上限、先准入再领取、锁顺序、事务与授权边界，未调整外部模型用量。测试结果、短测方法和剩余风险见[运行评估](../evaluation/rev-004-runtime.md)。

| 阶段 | 文件、决策与实测 | 状态 |
|---|---|---|
| C | AnalysisRenewal、AnalysisWorker、LeasePulse、EmbeddingInvoker、IndexTransactions、VectorIndexWorker 和 knowledge-index SQL。独立短事务、4 个非排队许可、锁后校验租约。RenewalChecks、LeasePulseTest、RenewalCapacityTest、EmbeddingInvokerTest 和 check-index-fence.py 覆盖连接耗尽、过期、取消、拒绝和清理 | 本地实施与验证 |
| D | RuntimeMeters、WorkerPool、WorkerLifecycle、四组工作器和领取查询。check-core.py 集成运行指标和实际进程退出断言。BenchmarkProbe 与 bench-workers.py 对照不同构建，隔离库回退演练、JFR、浏览器和后端回归 | 已完成本机短测，持续压测待 PERF-001 |
| E | README、架构、ADR-011、进度、学习笔记、评估报告和脱敏测量结果。自审核对失败路径、可见性、过期锁、指标与实际计数、分组关闭、身份隔离和费用边界 | 文档已交付，独立代码评审和负责人验收待办 |

自审发现与处置。修复了启动后可执行 JAR 缺少 SQL 资源、等锁后已过期的索引可续租、调度成员映射误加指标字段导致自动分析失败。移走 common 对 knowledge 的反向依赖。保留 common 到 model 的现有夹具依赖作为架构检查项。检测的同来源顺序、跨来源独立性、水位和确认回滚后恢复复用既有真实数据库测试。

建议整体提交 `refactor(runtime): migrate bounded workers to Java 25 virtual threads`。Stage C/D/E 的分阶段建议见第 5 节。
