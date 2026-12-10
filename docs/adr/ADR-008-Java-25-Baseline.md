# ADR-008 · 后端切换到 Java 25

- 状态：Accepted，负责人确认使用 JDK 25。
- 关联：NFR-MAINT-01。

本机终端和 IDEA Project SDK 已配置 JDK 25，原 Maven 编译目标为 Java 21。将 Spring Boot 父 POM 使用的 `java.version` 提升到 25，使开发、测试和运行使用同一版本基线。Spring Boot 4.1.3 支持 Java 25，沿用现有 Maven Wrapper 3.9.11 和 Spring AI 2.0.3。[Spring Boot 系统要求](https://docs.spring.io/spring-boot/4.1/system-requirements.html)

新构建产物需要 Java 25 或更高版本的运行环境。历史发布标签和实验记录保留各自的 Java 版本。
