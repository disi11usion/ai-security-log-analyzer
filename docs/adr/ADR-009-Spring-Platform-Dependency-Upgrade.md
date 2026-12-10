# ADR-009 · Spring 平台依赖升级

- 状态：Accepted
- 关联：NFR-MAINT-01

Spring Boot 父 POM 升级至 4.2.0，与 Spring AI 2.1.0 配套，继续以 JDK 25 构建。Spring Framework、Spring Security、Spring Session 和 JUnit 等组件沿用 Boot 的托管版本。Spring AI 仍只声明本地 Mock 使用的模型接口依赖。[Spring Boot 发布说明](https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/) · [Spring AI 兼容说明](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/)

用父 POM 的属性更新 PostgreSQL JDBC 42.7.15 和 Tomcat 11.0.30，纳入官方发布的补丁。Hibernate Validator 9.2.0.Final 仍实现 Jakarta Validation 3.1。Flyway 核心和 PostgreSQL 模块统一升级为 13.13.0，验证已有迁移历史的兼容性。[pgJDBC](https://jdbc.postgresql.org/changelogs/2026-11-23-42.7.15-release/) · [Tomcat](https://tomcat.apache.org/download-11.cgi) · [Hibernate Validator](https://hibernate.org/validator/releases/9.2/) · [Flyway](https://documentation.red-gate.com/flyway/release-notes-and-older-versions/release-notes-for-flyway-engine)
