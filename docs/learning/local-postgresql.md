# DB-LOCAL · 在 macOS 工作区管理 PostgreSQL

本任务沿用 SRS 的原生 PostgreSQL 部署和架构文档的备份恢复要求。入口为 [db.sh](../../scripts/db.sh)、[Spring 配置](../../backend/src/main/resources/application.properties) 和 [Git 忽略规则](../../.gitignore)。业务接口和 Flyway 版本保持不变。

## 日常使用与设计取舍

1. PostgreSQL 程序由 Homebrew 提供。实例用 `pg_ctl -D` 绑定到根目录下的 `.local/postgres/data`。JDBC 控制连接目的地，数据文件位置由服务端决定。手动启停可以避免影响同机其他项目。多个工作区不能同时占用 15432。
2. 仅监听 IPv4 回环地址，TCP 使用 SCRAM。备份走数据目录中的私有 Unix 套接字，使用 peer 校验同名系统账号。目录权限 0700，备份 0600。项目内备份随工作区一起丢失的风险仍在。
3. 逻辑备份可在新实例重建表和索引。恢复前准备好对应角色和扩展，恢复后核对扩展版本、索引和业务内容。文件摘要用于发现文件变化，归档可读性和实际还原也要单独验证。
4. `./scripts/db.sh status` 查看进程，启动失败检查 `.local/postgres/logs/postgres.log`。脚本不会自动初始化空库。若原本有数据却找不到目录，先核对工作区和备份。

## 首次新建空实例

仅供尚未初始化且需要新建的工作区使用。已迁移的工作区只需 `./scripts/db.sh start`。在仓库根目录运行，确保 PATH 指向 PostgreSQL 19 且已安装 pgvector。初始化时交互设置数据库密码。

```bash
(
  set -eu
  umask 077
  data="$PWD/.local/postgres/data"
  test ! -e "$data"
  mkdir -p "$PWD/.local/postgres"
  initdb -D "$data" --encoding=UTF8 --locale=en_US.UTF-8 --auth-local=peer --auth-host=scram-sha-256 -W
  printf "\nlisten_addresses = '127.0.0.1'\nport = 15432\nunix_socket_directories = '.'\n" >> "$data/postgresql.conf"
  ./scripts/db.sh start
  createdb -h "$data" -p 15432 security_log_analyzer
)
```

在 `backend/.env` 填写 `DATABASE_URL=jdbc:postgresql://127.0.0.1:15432/security_log_analyzer`，用户名为初始化实例的系统账号，密码为交互设置的值。空库首次启动按 README 配置管理员。此本地方案沿用实例管理员角色，部署前应分离迁移与应用权限。

## 备份与恢复演练

`./scripts/db.sh backup` 使用 `pg_dump -Fc`，完整读取归档后输出文件路径。另存一份到项目外的私有目录。归档包含用户、会话和业务数据，不能提交或公开。以下示例在同一实例新建独立演练库，先将 `DUMP` 设为要检查的归档绝对路径。演练库同名时命令会停止。

```bash
(
  set -eu
  test -f "${DUMP:?Set DUMP to an archive path}"
  export PGHOST="$PWD/.local/postgres/data" PGPORT=15432 PGUSER="$(id -un)"
  unset PGHOSTADDR PGSERVICE
  createdb analyzer_restore_check
  pg_restore --exit-on-error --single-transaction -d analyzer_restore_check "$DUMP"
  psql -X -d analyzer_restore_check -c 'SELECT count(*) FROM security_event'
)
```

## 2026-12-18 实测与验收

- 原库逻辑归档在项目外校验 SHA-256，使用 `pg_restore -C --exit-on-error` 实际还原到独立实例。服务端 PostgreSQL 19.0，pgvector 从原库登记的 0.8.7 变为本机可新装的 1.0.0。
- 固定 UTC，把每行转成 JSONB 后计算 SHA-256，按行摘要排序后再次汇总哈希并比较行数。38 张表一致，含 2,159 条事件、21 条告警、4 份分析、50 份文档和 3,623 个向量。向量均为 256 维，抽取一条查询最近邻，余弦距离为 0。此排序方式适合当前小库，大库需分批。
- 两个队列索引的类型转换表达式经恢复后不同。在新库事务内按 V007、V008 原定义重建后，96 项索引定义均一致且有效，4 个序列的 last_value 一致。
- 验证了缺少实例时拒绝操作、重复启动、停止、停库拒绝备份、重启、非法参数及备份。确认后删除 5432 的原项目库，复查该库数量为 0。重启新实例并运行现有 JAR 的非 Web Mock 模式，观察到 15432 上的 JDBC 连接，18 项 Flyway 通过，表内容摘要保持一致。未跑完整 CI、Web 或真实模型。上述首次新建和演练库示例未单独执行。

## 练习与面试

独立练习：为脚本增加只读 `check` 子命令，校验实际数据目录、端口与 Flyway 最新成功版本，在实例错配时返回非零状态。

1. 为什么修改 JDBC URL 无法搬移已有数据？
2. 如何避免在多个 PostgreSQL 实例之间误备份或误删？
3. 为什么表行数相同仍需验证数据摘要、序列与索引？
4. 为什么同一台机器上的两个数据库可能登记不同的扩展版本？

建议提交信息为 `chore(db): manage a project-local PostgreSQL cluster`。
