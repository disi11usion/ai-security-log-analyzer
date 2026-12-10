# Maven 编译目标与 JDK

终端的 `JAVA_HOME` 决定 Maven Wrapper 使用哪个 JDK。IDEA 则可以分别为项目、Maven Runner 和运行配置选择 JDK。使用 `./mvnw -v` 查看 Maven 实际使用的版本。

[backend/pom.xml](../../backend/pom.xml) 的 `java.version` 由 Spring Boot 父 POM 用作 Java 编译目标。JDK 25 可以使用 `--release 21` 生成 Java 21 字节码，也可以使用 `--release 25` 生成 Java 25 字节码。当前项目使用后一种配置。Java 25 的 class major version 为 69。[Maven 编译插件](https://maven.apache.org/components/plugins-archives/maven-compiler-plugin-3.15.0/compile-mojo.html) · [Java 虚拟机规范](https://docs.oracle.com/en/java/javase/26/docs/specs/jvms26.pdf#page=14)

本地验证时，在 `backend/` 运行 `./mvnw -v` 和 `./mvnw clean package`。用 `javap -verbose target/classes/com/aisecurityloganalyzer/SecurityLogAnalyzerApplication.class` 核对 class 文件版本。

复习题

1. 为什么 IDEA 显示 JDK 25 时，Maven 仍可能编译出 Java 21 字节码？
2. 为什么使用 JDK 25 构建成功后，生成的 JAR 仍需在目标运行环境启动验证？
