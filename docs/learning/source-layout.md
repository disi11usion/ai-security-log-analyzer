# 学习笔记 · 按功能整理前后端代码

## 从功能找到代码

后端先按功能进入 `demo` 或 `log`，再按职责找文件。`api` 处理 HTTP 请求，`application` 编排用例和事务，`model` 保存功能内部使用的数据类型，`repository` 绑定参数、执行 SQL 及映射结果。SSH 文本解析单独放在 `demo/ingestion`。共享的 IP 校验和 SQL 加载位于 `common`。

前端入口和路由放在 `app`，页面和各自请求放在 `features`。在同一功能文件夹可以找到页面使用的接口封装。`shared` 放多个功能复用的 API 请求基础、UTC 格式化和工作台样式。

## 两条阅读路线

1. SSH 导入从 [TextImportController](../../backend/src/main/java/com/aisecurityloganalyzer/demo/api/TextImportController.java) 进入，读取 [SshTextParser](../../backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/SshTextParser.java) 如何解析一行，再看 [DemoIngestionService](../../backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java) 如何协调 Repository 和事务。
2. 日志查询从 [LogExplorer](../../frontend/src/features/logs/LogExplorer.tsx) 的筛选表单开始，跟随 [log-api](../../frontend/src/features/logs/log-api.ts) 到 [LogController](../../backend/src/main/java/com/aisecurityloganalyzer/log/api/LogController.java)，最后用 [LogRepository](../../backend/src/main/java/com/aisecurityloganalyzer/log/repository/LogRepository.java) 找到实际 SQL。

## 为什么没有把所有文件放进同一个 Repository 或组件目录

功能优先让一次需求通常只需要查看相关模块。职责目录则说明 HTTP、用例、查询各自负责什么。Java 子包是独立的包，移动后只把其他子包需要调用的类型和方法设为公开。SQL 资源继续从 classpath 加载，Java 包名和 SQL 文件路径各有自己的组织方式。

## 验证和复习

Java 21 从新构建目录打包，4 项 SQL 资源测试通过。隔离数据库上的 JSON 导入、SSH 文本导入、日志查询回归通过，Chrome 验证日志页面。前端 TypeScript 与 Vite 构建通过。

1. 想修改日志详情的响应字段，要检查哪三个位置？
2. 为什么移动 Controller 时需要更新 Java 包名，HTTP 路径却可以继续用原值？
3. 为什么日志列表的具体接口放在 `features/logs`，而多个功能复用的请求错误处理放在 `shared/api`？
