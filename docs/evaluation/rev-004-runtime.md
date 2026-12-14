# REV-004 · 本机并发验证与短时性能对照

2026-12-14 · dev · 基线 `cb5148a`。对应 [ADR-011](../adr/ADR-011-Virtual-Thread-Execution.md) 与[实施计划](../plans/REV-004-Java-25-Virtual-Threads.md)。本次只用本地合成数据。未发出真实模型请求，未将日志、凭据、转储或录制文件加入版本库。

## 1. 结论

四组并发仍为 2/1/1/1。正常输入 100 events/s 时新版的检测 p95 为 255～257 ms。饱和输入 300 events/s 时，窗口内约完成 185 events/s，两轮结束时还有 92～94 批，停止输入后均排空。旧版表现相近。每次最多领取一批，两个检测槽完成后分别等待 250 ms，每批 25 条的理论上限即使忽略工作耗时也仅 200 events/s。迁移没有提高该上限。

值得跟进的是进程退出。原版观测 17～19 ms，新版 323～345 ms。测试在队列排空后发 SIGTERM，包含整个 JVM 退出、操作系统调度和驱动等待。单独回退演练中 Worker 排空日志为 0 ms（毫秒粒度）。未隔离出进程退出差异的唯一原因，不据此推断是数据库回滚、虚拟线程调度或 Web 容器的单项耗时。

## 2. 对照方法和数据

环境为 macOS 27.0.1 arm64、16 个逻辑 CPU、128 GiB 内存、Java 25.0.2、PostgreSQL 19.0 与 pgvector 1.0.0。各 JVM 指定 `-XX:ActiveProcessorCount=4 -Xms128m -Xmx512m`，未绑定物理核心或限制整机内存。数据库和请求驱动均在同机。普通池与续租池总和固定为 10。四组工作器保持默认限制，自动模型策略关闭。

每个样本使用新库和新 JVM，插入 10 万条合成历史行，11 个客户端完成登录与预热查询。10 个读客户端各每秒一次读取 50 条，另一个客户端分别按 4 或 12 批/秒写入，轮换 8 个来源。每批 25 条，写请求计入 CSRF 获取。每个版本每档两轮，每轮 20 秒。测量 3,200 次读、2,560 次写、64,000 条新事件。写入数与接受数核对、任务终态和未分类事件检查通过。没有测试外部模型或产生新的 API 费用。

平台版和 B 版按轮交换顺序，C、D 依次另测。平台和 B 都共享 10 个连接，B 同时改变了生命周期。C 包含 9+1 和取消改造，D 加入了指标。各阶段不改变业务并发。并行运行的本机构建和测试可能产生干扰。B、C 为当时本地中间产物，不对应单独发布版本。下表为各轮统计量的算术平均，非合并样本分位数。[全部 16 次测量](rev-004-runtime.jsonl)包括单轮分位数、观测峰值及退出时长。

| 构建 | 输入 events/s | 完成 events/s | 读 p95 ms | 写 p95 ms | 检测 p50 / p95 / p99 ms | 峰值待处理批数 | 退出 ms |
|---|---:|---:|---:|---:|---:|---:|---:|
| 平台 | 100 | 99.8 | 16.5 | 29.5 | 110 / 260 / 269 | 1 | 18.5 |
| 平台 | 300 | 183.4 | 7.4 | 20.4 | 6325 / 12374 / 12934 | 94 | 17.5 |
| B | 100 | 99.8 | 17.2 | 28.3 | 129 / 259 / 267 | 1 | 336.0 |
| B | 300 | 184.6 | 9.5 | 19.7 | 6293 / 12303 / 12873 | 93 | 338.5 |
| C | 100 | 99.8 | 18.0 | 30.0 | 101 / 255 / 262 | 1 | 327.0 |
| C | 300 | 183.4 | 8.5 | 18.8 | 6291 / 12188 / 12741 | 93 | 328.0 |
| D | 100 | 99.8 | 15.6 | 26.7 | 138 / 256 / 273 | 1 | 334.0 |
| D | 300 | 184.6 | 8.5 | 17.2 | 6290 / 12230 / 12778 | 93 | 336.0 |

| 构建 | 输入 events/s | JVM CPU % | 堆峰值 MiB | RSS 峰值 MiB | 主池平均借用 μs | 失权日志条数 |
|---|---:|---:|---:|---:|---:|---:|
| 平台 | 100 | 28.1 | 95.5 | 341.5 | 45.3 | 0 |
| 平台 | 300 | 30.2 | 98.0 | 343.0 | 5.0 | 0 |
| B | 100 | 29.1 | 94.5 | 347.5 | 87.9 | 0 |
| B | 300 | 32.8 | 97.0 | 338.0 | 18.9 | 0 |
| C | 100 | 28.9 | 95.0 | 341.5 | 130.9 | 0 |
| C | 300 | 31.9 | 97.0 | 332.5 | 23.0 | 0 |
| D | 100 | 24.6 | 96.5 | 332.0 | 75.6 | 0 |
| D | 300 | 29.1 | 99.5 | 353.0 | 23.6 | 0 |

完成率按测量窗口内已成功检测的批次数计算，分位数覆盖排空后的全部新批次，从 detection_task.created_at 到 completed_at。CPU 由进程 CPU 时间差换算，100% 对应约一个核心。每 500 ms 更新 JVM 采样，驱动约每秒一次采集最近的堆、CPU、Hikari 借用计数与总耗时，另读 RSS 和队深。堆、RSS 和队深为观测峰值。负载样本中 LEASE_LOST 日志为 0，按完成批次计为 0/2560，未单独记录每次租约尝试，不能外推真实模型的租约丢失率。

**限制**。这组短测用于识别明显回归。未执行第 6 节规划的一分钟预热、五分钟持续负载、三轮交替或多机压测，不能用来签收 NFR-PERF-01～03。没有证据支持虚拟线程必然提升吞吐。跨池连接等待、退出延迟及高负载下的调度公平性需在 PERF-001 复验。

### 复现

先准备由基线源代码构建的 JAR 和当前版本的测试类。脚本使用本机临时集群，只将应用绑定至 127.0.0.1。依赖 psql、initdb、pg_ctl、ps 等本地工具。构建已经在本机验证，长测命令可用 `--seconds 300 --rounds 3` 覆盖时长和轮次。

```sh
(cd backend && ./mvnw -o -B -ntp -Pcoverage verify)
python3 backend/scripts/bench-workers.py /path/to/cb5148a.jar backend/target/ai-security-log-analyzer-0.1.0-SNAPSHOT.jar --seconds 20 --rounds 2
```

[驱动脚本](../../backend/scripts/bench-workers.py)通过测试类路径上的 [BenchmarkProbe](../../backend/src/test/java/com/aisecurityloganalyzer/common/BenchmarkProbe.java) 采集进程数据。队深超过 1,500 批、应用 RSS 超过 1.5 GiB、负载时间偏差过大、排空超时或异常响应时终止本次测量。结果只保留数值，原始应用日志随临时目录删除。

## 3. 可靠性与回退

- `python3 backend/scripts/check-toolchain.py` 通过。Maven Wrapper 3.9.11、Python 3.15.3。backend 下 `./mvnw -o -B -ntp -Pcoverage verify` 82 项全部通过，失败、错误、跳过均为 0。根目录 `python3 backend/scripts/quality-report.py` 报告 JUnit 行覆盖 1234/3154（39.12%），分支 715/1778（40.21%）。独立进程集成验证未计入 JaCoCo。
- `python3 backend/scripts/check-core.py` 在隔离库执行 16 个迁移与 10 套集成（49.1 s），另有实际 HTTP、默认执行器、CLI 退出、索引锁后过期、续租专用池、REV-003、回环合同和账本专项通过。POSIX 下每个成功套件检查 SIGTERM 后收尾日志。
- 先在旧 SQL 上复现等锁后错误续租。修复后用 [check-index-fence.py](../../backend/scripts/check-index-fence.py) 确认等待方在租约有效时已被行锁阻塞，等数据库时钟过期才放行。renew、ready、fail 均更新 0 行。就绪条件使用真实已完成的索引。
- [RenewalChecks](../../backend/src/test/java/com/aisecurityloganalyzer/analysis/application/RenewalChecks.java) 在普通池 9 个连接全部借出时验证心跳和末次续租；追加行锁阻塞，收到 SQLSTATE 57014 后释放阻塞，再次续租成功。错误令牌、超过单次上限、租约过期均被拒绝。脚本先停止常规消费者，单独触发这些故障。消费者占满仍不影响其他工作组的用例见 WorkerPoolTest。
- 取消模拟覆盖任务开始前超时、四次在途调用忽略中断、第五次拒绝、提供方异常、关闭和许可恢复。已发送结果未知仍按原有账本保留。未验证真实云端并发、费用或外部服务断网。
- frontend 下 `bun test` 13 项全过，`bun run build` 成功，主 JS 783.64 kB，保留既有体积警告。`python3 backend/scripts/check-browser.py` 通过 1440×920 和 390×844 两视口的登录、读取重试、自动与人工 Mock、管理员恢复、退出及账户隔离。
- 本地另起合成库演练回退。新版禁用检测接收同来源 5 个事件，确认单个 PENDING 批次，SIGTERM 后启动 `cb5148a` 完成批次，再切回新版，确认仅 1 个任务、1 条告警、命中 5 次。过程中未清队列和重置租约。未在旧版重新处理过期索引，回退前仍须先排空索引作业。
- 该演练首次启动使用 JFR profile 额外启用 VirtualThreadStart/End。jcmd 转储可见 analysis-slot-0，短录制显示启动与结束各 21 次，Pinned 和 SubmitFailed 均 0。只覆盖该演练，不能据此保证没有泄漏。详见[诊断方式](../learning/rev-004-virtual-threads.md)。

## 4. 观测和审查边界

默认 SimpleMeterRegistry，设置 `--runtime.metrics.log-enabled=true` 改为按分钟记录聚合指标。未引入 Actuator 或公网端点。仅使用固定的工作组、结果、调用类型和池名。日志分支在本地演练启动并关闭，未等待完整分钟验证定时导出。

| 指标 | 含义 |
|---|---|
| worker.active / available | 正在执行 runOne 的槽和剩余容量，包含尚未取得任务的数据库轮询 |
| worker.events | CLAIMED 为进入一次尝试，RETRIED 记录重复尝试，COMPLETED 包含业务跳过，FAILED 按尝试计，LOST、CANCELLED、POLL_ERROR、REJECTED 分列；一次尝试可有多个信号 |
| worker.queue.wait / execution | 检测和分析从任务创建算等待，意图与索引从可用时间算等待。执行时长从已取得工作起，调度意图的执行不含事务最终提交 |
| worker.queue.pending | 按需一次查询四组 PENDING 总数，缓存 30 秒，含退避和冻结来源，不含在途；不可用时 NaN |
| analysis.renewal / worker.shutdown | 续租成功、租约丢失、依赖不可用，以及后台排空的完成状态和耗时 |
| provider.active / hikaricp.connections.* | 嵌入与 Chat 在途、回环共享额度使用和两个池的活动、空闲、等待与借用时间。各调用类型可能重叠，不相加 |

审查为作者自审和自动化反例验证。未获得独立评审者的结论，人工验收待办。无后端 Dockerfile 或 Compose，Docker Desktop 未运行。未启动容器或验证容器 PID 1 退出。应用镜像、部署及 stop_grace_period 仍待 DEP-001。
