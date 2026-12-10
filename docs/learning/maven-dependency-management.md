# Maven 父 POM 与依赖管理

[backend/pom.xml](../../backend/pom.xml) 通过 Spring Boot 父 POM 统一应用框架、基础依赖及构建插件的版本。Spring AI BOM 让 AI 模块版本一致，它只定义管理规则。实际引入的模块由 dependencies 决定。

某个依赖的补丁尚未进入 Boot BOM 时，可以通过父 POM 提供的属性更新整个依赖族。例如 tomcat.version 对齐嵌入式 Tomcat 的 core、EL 和 WebSocket。flyway.version 同时管理核心与 PostgreSQL 适配器，避免两者的 API 版本错配。[Spring Boot 托管依赖](https://docs.spring.io/spring-boot/4.2/appendix/dependency-versions/coordinates.html)

在 backend 目录执行 `./mvnw dependency:tree` 查看最终解析版本，再执行 `./mvnw clean package` 验证构建。也可以用 `jar tf target/ai-security-log-analyzer-0.1.0-SNAPSHOT.jar` 查看实际打包的 BOOT-INF/lib。数据库驱动或迁移工具更新后，在隔离库启动 JAR，并分别测试空库和已保存的迁移历史。

复习题

1. 为什么升级一个父 POM 时，可能同时改变多项依赖和 Maven 插件？
2. 为什么只验证空库迁移无法证明旧库可以升级？
