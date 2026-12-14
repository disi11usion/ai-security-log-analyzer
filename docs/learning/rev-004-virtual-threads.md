# REV-004 · 虚拟线程与任务所有权

本笔记记录 REV-004 的设计、实现与验证，配合[审计表](../plans/REV-004-Java-25-Virtual-Threads.md)和 [ADR-011](../adr/ADR-011-Virtual-Thread-Execution.md)阅读。建议从 [WorkerPool](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerPool.java) 开始，沿 [DetectionQueue](../../backend/src/main/java/com/aisecurityloganalyzer/detection/application/DetectionQueue.java)、[LeasePulse](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/LeasePulse.java) 和 [EmbeddingInvoker](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/embedding/EmbeddingInvoker.java) 检查每个资源由谁释放。

## 五个关键点

1. **执行线程和资源容量分开计算**。Java 25 允许阻塞中的虚拟线程卸载，让载体处理别的工作。CPU 密集型规则不会自动变快。native 或外部函数仍可能固定载体。即使可以卸载，持锁等待 JDBC 仍会挡住需要同一把锁的 close。参见 [Java 25 虚拟线程指南](https://docs.oracle.com/en/java/javase/25/core/virtual-threads.html)。
2. **拉取与隔离**。先有空槽再领取，积压留在 PostgreSQL。Stage B 每槽维护固定延迟节拍，每轮新建虚拟线程。代价是空轮询也有创建成本，收益是每次尝试的中断、事务和上下文边界明确。
3. **事务有线程边界**。把 @Transactional 方法里的 SQL 移到另一线程不会带走事务。检测在同一轮中注册 afterCompletion，只有确认回滚才能凭原令牌做条件恢复。中断和事务提交可能竞速。
4. **取消有两个时刻**。假设四个嵌入调用都超时，Future 已取消，但供应商仍卡在 I/O。立刻还许可会使第五个调用进入。用外层执行包装负责实际退出时释放，拒绝或从未执行的路径另行一次性收回。
5. **租约是有期限的写入权**。30 秒租约在第 10 秒发起续租，若取连接花 30 秒，SQL 执行前已失权。独立线程只能隔离执行，给连接留容量还需权衡普通请求吞吐。最后仍靠锁后时间、令牌和绝对截止点拒绝过期写入。

## Stage B · 为什么 Maven 里通过，打包后却找不到 SQL

[WorkerLifecycle](../../backend/src/main/java/com/aisecurityloganalyzer/common/WorkerLifecycle.java) 用同一把短锁决定某轮是否可以进入 runOne。若先获准，关停时按在途处理；若关门在先，即使线程已经启动也不会领取。等待子线程退出、执行 SQL、处理中断都在锁外。这个顺序避免把数据库锁等待变成所有组的阻塞。

后台线程不应继承可继承线程变量。第一次实现设置 `inheritInheritableThreadLocals(false)` 后，线程上下文类加载器也回到了系统加载器。Maven 测试时 SQL 在平铺的 classpath 上。Boot 可执行 JAR 则需要应用类加载器读取嵌套资源，造成四组轮询同时失败。修复只执行 `poll.setContextClassLoader(WorkerPool.class.getClassLoader())`，保持身份隔离。[RuntimeChecks](../../backend/src/test/java/com/aisecurityloganalyzer/common/RuntimeChecks.java) 在打包环境用全新的 SqlLoader 验证，避免 SQL 缓存掩盖问题。

## Stage C～E · 如何验证容量、取消和锁后时间

- [AnalysisRenewal](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/repository/AnalysisRenewal.java) 独立使用一个池和一个事务管理器。测试借完全部 9 条普通连接后先让心跳续租，再做末次检查。模拟阻塞更新触发数据库超时，释放锁后再次续租，验证连接仍可用。测试代码见 [RenewalChecks](../../backend/src/test/java/com/aisecurityloganalyzer/analysis/application/RenewalChecks.java)。
- [EmbeddingInvokerTest](../../backend/src/test/java/com/aisecurityloganalyzer/knowledge/embedding/EmbeddingInvokerTest.java) 用闩锁模拟供应商忽略中断。外层 Runnable 管理许可，内层 FutureTask 管理结果。取消发生在任务真正启动前，内层可以不执行，但外层仍要回收许可。
- PostgreSQL 的 now() 在同一事务内固定。语句开始时剩余 1 秒租期，等待行锁 2 秒后，now() 仍然可能判为有效。先用 FOR UPDATE 取得目标行，再验证 clock_timestamp() 和令牌。仅替换时间函数仍可能让条件在等待前求值。用 [check-index-fence.py](../../backend/scripts/check-index-fence.py) 观察真实等待关系而非猜测执行时机。
- [RuntimeMeters](../../backend/src/main/java/com/aisecurityloganalyzer/common/RuntimeMeters.java) 区分在途槽、排队和执行时长。每组用量是有限枚举，逐个任务的信息留在受控日志。短测中每批 25 条、2 个槽各等 250 ms，忽略处理时间也只能执行 8 批/秒。将平台线程改成虚拟线程并不会消除轮询节拍的限制。

## 本地诊断

只在隔离合成环境使用。将 PID 和 OUT 设为目标 Java 进程号与私有临时目录，文件名每次换新。

```sh
jcmd "$PID" Thread.dump_to_file -format=json "$OUT/threads.json"
jcmd "$PID" JFR.start name=rev004 settings=profile duration=60s filename="$OUT/rev004.jfr"
# 录制完成后
jfr summary "$OUT/rev004.jfr"
jfr print --events jdk.VirtualThreadPinned,jdk.VirtualThreadSubmitFailed "$OUT/rev004.jfr"
```

结合任务登记数、Hikari 等待和数据库锁判断阻塞。需要计数时在短时自定义 JFR 配置开启 VirtualThreadStart/End，这两项默认关闭。没有超过阈值的固定事件不能证明没有争用。转储和录制可能含敏感运行资料，禁止提交原件。上述录制未在 Stage A 执行。

## 测试、练习与面试

基线 Maven 66 项和 PostgreSQL 10 套通过。临时 Filter 和执行器内断言显示开启 Boot 配置后两者使用虚拟线程，手工创建的 5 个消费者仍用平台线程。Stage B 最终通过 Maven 75 项（含 11 项 WorkerPoolTest）与 PostgreSQL 10 套集成。真实 HTTP、打包资源、非 Web 退出、协调器中断及分组宽限检查均通过。Stage C～E 通过 82 项单测、10 套集成及数据库专项。实测数据和适用范围见[评估](../evaluation/rev-004-runtime.md)。

**独立练习**。实现一个仅允许两项并发的虚拟线程调用器。用两个闩锁让两个任务忽略中断直到放行，取消 Future 后断言第三项被拒绝。释放一个任务后只允许再进入一个任务，再模拟提交失败并验证最终可用许可恰为 2。测试不依赖固定睡眠。

1. 为什么把平台线程工厂换成虚拟线程工厂仍会复用线程？
2. 为什么完成后延迟和固定频率提交在积压时表现不同？
3. 如何让停机期间的领取、回滚确认和恢复具有明确顺序？
4. 为什么心跳线程独立仍可能丢租，如何用 PostgreSQL 验证？
5. 怎样区分迁移收益和连接池重新分配的影响？

建议提交 `refactor(runtime): migrate bounded workers to Java 25 virtual threads`。
